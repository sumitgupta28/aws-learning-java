package com.example.quickbite.debug.service;

import com.example.quickbite.auth.domain.LoginCode;
import com.example.quickbite.debug.dto.IndexResponse;
import com.example.quickbite.order.domain.Order;
import com.example.quickbite.restaurant.domain.Restaurant;
import com.example.quickbite.user.domain.User;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexField;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.stereotype.Service;

/** Reads live index metadata from MongoDB for the four collections. */
@Slf4j
@Service
@RequiredArgsConstructor
public class IndexInspectionService {

    private final MongoTemplate mongoTemplate;

    /**
     * Lists the active indexes of users, restaurants, orders and loginCodes.
     *
     * @return index metadata per collection
     */
    public List<IndexResponse> inspect() {
        final List<IndexResponse> result = new ArrayList<>();
        for (final Class<?> type : List.of(User.class, Restaurant.class, Order.class, LoginCode.class)) {
            final String collection = mongoTemplate.getCollectionName(type);
            for (final IndexInfo info : mongoTemplate.indexOps(type).getIndexInfo()) {
                result.add(toResponse(collection, info));
            }
        }
        log.info("Inspected {} indexes", result.size());
        return result;
    }

    private IndexResponse toResponse(final String collection, final IndexInfo info) {
        final List<IndexResponse.Key> keys = info.getIndexFields().stream()
                .map(f -> new IndexResponse.Key(f.getKey(), direction(f)))
                .toList();
        final Long ttl = info.getExpireAfter().map(d -> d.getSeconds()).orElse(null);
        return new IndexResponse(collection, info.getName(), keys, kinds(info, keys, ttl), info.isUnique(), ttl);
    }

    private String direction(final IndexField field) {
        if (field.isGeo()) {
            return "2dsphere";
        }
        return Sort.Direction.DESC.equals(field.getDirection()) ? "-1" : "1";
    }

    private List<String> kinds(final IndexInfo info, final List<IndexResponse.Key> keys, final Long ttl) {
        final List<String> kinds = new ArrayList<>();
        if ("_id_".equals(info.getName())) {
            kinds.add("primary");
            return kinds;
        }
        if (info.isUnique()) {
            kinds.add("unique");
        }
        if (ttl != null) {
            kinds.add("TTL");
        }
        if (info.getIndexFields().stream().anyMatch(IndexField::isGeo)) {
            kinds.add("2dsphere");
        }
        if (keys.stream().anyMatch(k -> "tags".equals(k.field()))) {
            kinds.add("multikey");
        }
        if (keys.size() >= 3) {
            kinds.add("compound ESR");
        } else if (keys.size() == 2) {
            kinds.add("compound");
        }
        return kinds;
    }
}
