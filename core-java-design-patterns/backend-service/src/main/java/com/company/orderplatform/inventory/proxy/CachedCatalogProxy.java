package com.company.orderplatform.inventory.proxy;

import com.company.orderplatform.inventory.flyweight.ProductSpec;
import com.company.orderplatform.inventory.service.CatalogService;
import com.company.orderplatform.inventory.service.InMemoryCatalogService;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/**
 * Guards and caches catalog reads before invoking the underlying catalog.
 */
@Primary
@Service
public final class CachedCatalogProxy implements CatalogService {

    private final InMemoryCatalogService delegate;
    private final ConcurrentMap<String, ProductSpec> cache = new ConcurrentHashMap<>();

    /**
     * Creates the proxy around the canonical catalog.
     *
     * @param delegate canonical catalog
     */
    public CachedCatalogProxy(final InMemoryCatalogService delegate) {
        this.delegate = delegate;
    }

    @Override
    public Optional<ProductSpec> findById(final String productId) {
        if (productId == null || productId.isBlank() || productId.length() > 64) {
            return Optional.empty();
        }
        final ProductSpec cached = cache.get(productId);
        if (cached != null) {
            return Optional.of(cached);
        }
        return delegate.findById(productId).map(product -> {
            cache.putIfAbsent(productId, product);
            return product;
        });
    }
}
