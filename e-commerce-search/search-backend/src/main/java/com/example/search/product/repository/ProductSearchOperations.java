package com.example.search.product.repository;

import com.example.search.product.domain.ProductHit;
import com.example.search.product.dto.ProductSearchCriteria;
import java.util.List;

/** Dynamic search contract implemented with the JPA Criteria API. */
public interface ProductSearchOperations {

    /**
     * Searches products using only the filters present in the criteria.
     *
     * @param criteria normalised filters
     * @return matching products with optional relevance, ordered as requested
     */
    List<ProductHit> search(ProductSearchCriteria criteria);
}
