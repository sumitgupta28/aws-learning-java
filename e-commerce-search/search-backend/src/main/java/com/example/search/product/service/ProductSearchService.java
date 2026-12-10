package com.example.search.product.service;

import com.example.search.product.dto.ProductSearchCriteria;
import com.example.search.product.dto.SearchResponse;
import com.example.search.product.dto.SortOrder;
import com.example.search.product.mapper.ProductMapper;
import com.example.search.product.repository.ProductSearchRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Normalises search filters and delegates to the repository. */
@Slf4j
@Service
@Transactional(readOnly = true)
public class ProductSearchService {

    private final ProductSearchRepository repository;
    private final ObjectMapper objectMapper;
    private final ProductMapper mapper;

    /**
     * Creates the service.
     *
     * @param repository search repository
     * @param objectMapper JSON mapper
     * @param mapper entity to DTO mapper
     */
    public ProductSearchService(final ProductSearchRepository repository, final ObjectMapper objectMapper,
                                final ProductMapper mapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.mapper = mapper;
    }

    /**
     * Searches products.
     *
     * @param q          full-text query, optional
     * @param categoryId category filter, optional
     * @param minPrice   minimum price, optional
     * @param maxPrice   maximum price, optional
     * @param tags       tags that must all match, optional
     * @param color      shortcut for an attributes {@code color} filter, optional
     * @param attributes JSON object attributes must contain, optional
     * @param sort       sort order name, optional
     * @return the matching products and their count
     * @throws IllegalArgumentException when a parameter is invalid
     */
    public SearchResponse search(final String q, final Integer categoryId, final BigDecimal minPrice,
                                 final BigDecimal maxPrice, final List<String> tags, final String color,
                                 final String attributes, final String sort) {
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new IllegalArgumentException("minPrice must not be greater than maxPrice");
        }
        final List<String> cleanTags = tags == null ? List.of()
                : tags.stream().filter(t -> t != null && !t.isBlank()).map(String::trim).distinct().toList();
        final ProductSearchCriteria criteria = new ProductSearchCriteria(
                blankToNull(q), categoryId, minPrice, maxPrice, cleanTags,
                buildAttributesJson(color, attributes), SortOrder.fromParam(sort));
        final var items = repository.search(criteria).stream().map(mapper::toResponse).toList();
        log.info("Product search returned {} items (text={}, category={}, tags={})",
                items.size(), criteria.query() != null, categoryId, cleanTags.size());
        return new SearchResponse(items.size(), items);
    }

    private String buildAttributesJson(final String color, final String attributes) {
        final ObjectNode node = objectMapper.createObjectNode();
        try {
            if (attributes != null && !attributes.isBlank()) {
                final JsonNode parsed = objectMapper.readTree(attributes);
                if (!parsed.isObject()) {
                    throw new IllegalArgumentException("attributes must be a JSON object");
                }
                node.setAll((ObjectNode) parsed);
            }
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("attributes is not valid JSON");
        }
        if (color != null && !color.isBlank()) {
            node.put("color", color.trim().toLowerCase());
        }
        return node.isEmpty() ? null : node.toString();
    }

    private String blankToNull(final String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
