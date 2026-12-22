package com.example.highavailabilityecommerce.product.repository;

import com.example.highavailabilityecommerce.product.domain.Product;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides PostgreSQL access for products and inventory.
 */
public interface ProductRepository extends JpaRepository<Product, UUID> {
}

