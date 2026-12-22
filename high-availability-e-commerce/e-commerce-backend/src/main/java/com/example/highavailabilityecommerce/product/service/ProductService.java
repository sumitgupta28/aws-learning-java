package com.example.highavailabilityecommerce.product.service;

import com.example.highavailabilityecommerce.common.NotFoundException;
import com.example.highavailabilityecommerce.inventory.service.InventoryGateway;
import com.example.highavailabilityecommerce.product.domain.Product;
import com.example.highavailabilityecommerce.product.dto.ProductResponse;
import com.example.highavailabilityecommerce.product.repository.ProductRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads catalog data without exposing persistence entities.
 */
@Service
@Transactional(readOnly = true)
public class ProductService implements ProductCatalog {

    private final ProductRepository productRepository;
    private final InventoryGateway inventoryGateway;

    /**
     * Creates the product service.
     *
     * @param productRepository product repository
     * @param inventoryGateway inventory feature boundary
     */
    public ProductService(
            final ProductRepository productRepository,
            final InventoryGateway inventoryGateway
    ) {
        this.productRepository = productRepository;
        this.inventoryGateway = inventoryGateway;
    }

    /**
     * Lists the product catalog.
     *
     * @return sorted products
     */
    public List<ProductResponse> listProducts() {
        return productRepository.findAll(Sort.by("name")).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Gets one product.
     *
     * @param productId product identifier
     * @return product details
     */
    public ProductResponse getProduct(final UUID productId) {
        return productRepository.findById(productId)
                .map(this::toResponse)
                .orElseThrow(() -> new NotFoundException("Product not found: " + productId));
    }

    private ProductResponse toResponse(final Product product) {
        return new ProductResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getUnitPrice(),
                inventoryGateway.getInventory(product.getId()).availableQuantity()
        );
    }
}

