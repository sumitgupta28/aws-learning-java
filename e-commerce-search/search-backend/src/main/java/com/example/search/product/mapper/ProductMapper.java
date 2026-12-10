package com.example.search.product.mapper;

import com.example.search.product.domain.Product;
import com.example.search.product.domain.ProductHit;
import com.example.search.product.dto.ProductResponse;
import java.util.List;
import org.springframework.stereotype.Component;

/** Maps product entities to API responses. */
@Component
public class ProductMapper {

    /**
     * Converts a search hit to its response DTO.
     *
     * @param hit the hit
     * @return the DTO
     */
    public ProductResponse toResponse(final ProductHit hit) {
        final Product p = hit.product();
        return new ProductResponse(p.getId(), p.getCategoryId(), p.getName(), p.getDescription(), p.getPrice(),
                List.of(p.getTags()), p.getAttributes(), hit.relevance());
    }
}
