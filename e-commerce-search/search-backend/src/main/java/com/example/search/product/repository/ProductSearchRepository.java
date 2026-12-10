package com.example.search.product.repository;

import com.example.search.product.domain.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Spring Data JPA repository for products, extended with the dynamic Criteria-based search. */
@Repository
public interface ProductSearchRepository extends JpaRepository<Product, Long>, ProductSearchOperations {
}
