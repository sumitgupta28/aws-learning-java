package com.company.orderplatform.inventory.service;

import com.company.orderplatform.inventory.flyweight.ProductSpec;
import com.company.orderplatform.inventory.flyweight.ProductSpecFlyweightFactory;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * Deterministic local catalog used behind the catalog proxy.
 */
@Service
public final class InMemoryCatalogService {

    private final Map<String, ProductSpec> products;

    /**
     * Creates the catalog and interns all specifications.
     *
     * @param flyweightFactory shared flyweight factory
     */
    public InMemoryCatalogService(final ProductSpecFlyweightFactory flyweightFactory) {
        products = Map.of(
                "SKU-BOOK", flyweightFactory.intern(product(
                        "SKU-BOOK", "Architecture Book", "24.99", "0.80", "USD", "BOOK")),
                "SKU-KEYBOARD", flyweightFactory.intern(product(
                        "SKU-KEYBOARD", "Mechanical Keyboard", "79.00", "1.10", "USD", "ELECTRONICS")),
                "SKU-MOUSE", flyweightFactory.intern(product(
                        "SKU-MOUSE", "Wireless Mouse", "29.50", "0.20", "USD", "ELECTRONICS")),
                "SKU-LAMP", flyweightFactory.intern(product(
                        "SKU-LAMP", "LED Desk Lamp", "35.00", "0.65", "USD", "HOME")));
    }

    /**
     * Reads product metadata.
     *
     * @param productId product identifier
     * @return matching product
     */
    public Optional<ProductSpec> findById(final String productId) {
        return Optional.ofNullable(products.get(productId));
    }

    private ProductSpec product(
            final String id,
            final String name,
            final String price,
            final String weight,
            final String currency,
            final String category) {
        return new ProductSpec(id, name, new BigDecimal(price), new BigDecimal(weight), currency, category);
    }
}
