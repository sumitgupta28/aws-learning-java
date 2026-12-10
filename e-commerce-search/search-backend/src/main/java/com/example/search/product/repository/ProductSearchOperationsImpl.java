package com.example.search.product.repository;

import static com.example.search.product.config.PostgresSearchFunctionContributor.JSONB_CONTAINS;
import static com.example.search.product.config.PostgresSearchFunctionContributor.TAGS_CONTAIN;
import static com.example.search.product.config.PostgresSearchFunctionContributor.TS_MATCH;
import static com.example.search.product.config.PostgresSearchFunctionContributor.TS_RANK;

import com.example.search.product.domain.Product;
import com.example.search.product.domain.ProductHit;
import com.example.search.product.dto.ProductSearchCriteria;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;

/** Criteria API implementation of the dynamic search; unused filters add no predicate. */
@Slf4j
public class ProductSearchOperationsImpl implements ProductSearchOperations {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public List<ProductHit> search(final ProductSearchCriteria criteria) {
        final CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        final CriteriaQuery<Tuple> query = cb.createTupleQuery();
        final Root<Product> root = query.from(Product.class);

        final boolean hasText = criteria.query() != null;
        final Expression<Float> rank = hasText ? cb.function(TS_RANK, Float.class, cb.literal(criteria.query())) : null;
        query.multiselect(root, hasText ? rank : cb.nullLiteral(Float.class));

        final List<Predicate> where = new ArrayList<>();
        if (hasText) {
            where.add(cb.isTrue(cb.function(TS_MATCH, Boolean.class, cb.literal(criteria.query()))));
        }
        if (criteria.categoryId() != null) {
            where.add(cb.equal(root.get("categoryId"), criteria.categoryId()));
        }
        if (criteria.minPrice() != null) {
            where.add(cb.greaterThanOrEqualTo(root.get("price"), criteria.minPrice()));
        }
        if (criteria.maxPrice() != null) {
            where.add(cb.lessThanOrEqualTo(root.get("price"), criteria.maxPrice()));
        }
        if (criteria.tags() != null && !criteria.tags().isEmpty()) {
            where.add(cb.isTrue(cb.function(TAGS_CONTAIN, Boolean.class, root.get("tags"),
                    cb.literal(toPgArrayLiteral(criteria.tags())))));
        }
        if (criteria.attributesJson() != null) {
            where.add(cb.isTrue(cb.function(JSONB_CONTAINS, Boolean.class, root.get("attributes"),
                    cb.literal(criteria.attributesJson()))));
        }
        query.where(where.toArray(Predicate[]::new));

        final List<Order> order = new ArrayList<>();
        switch (criteria.sort()) {
            case PRICE_ASC -> order.add(cb.asc(root.get("price")));
            case PRICE_DESC -> order.add(cb.desc(root.get("price")));
            case RELEVANCE -> {
                if (hasText) {
                    order.add(cb.desc(rank));
                }
            }
        }
        order.add(cb.asc(root.get("id")));
        query.orderBy(order);

        log.debug("Executing product criteria search with {} predicates", where.size());
        return entityManager.createQuery(query).getResultList().stream()
                .map(t -> {
                    final Float r = t.get(1, Float.class);
                    return new ProductHit(t.get(0, Product.class), r == null ? null : r.doubleValue());
                })
                .toList();
    }

    private String toPgArrayLiteral(final List<String> values) {
        final StringBuilder literal = new StringBuilder("{");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                literal.append(',');
            }
            literal.append('"').append(values.get(i).replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
        }
        return literal.append('}').toString();
    }
}
