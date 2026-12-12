package com.example.paginationlab.repository;

import com.example.paginationlab.model.OrderTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Spring Data repository providing page-based transaction lookup.
 */
@Repository
public interface OrderTransactionRepository extends JpaRepository<OrderTransaction, Long> {

    /**
     * Finds a page while applying optional transaction filters.
     *
     * @param search email search fragment
     * @param category transaction category
     * @param status transaction status
     * @param pageable requested page and sort
     * @return matching transaction page
     */
    @Query(value = """
            SELECT * FROM order_transactions
            WHERE (:search IS NULL OR customer_email ILIKE CONCAT('%', CAST(:search AS VARCHAR), '%'))
              AND (:category IS NULL OR category = :category)
              AND (:status IS NULL OR status = :status)
            """, countQuery = """
            SELECT COUNT(*) FROM order_transactions
            WHERE (:search IS NULL OR customer_email ILIKE CONCAT('%', CAST(:search AS VARCHAR), '%'))
              AND (:category IS NULL OR category = :category)
              AND (:status IS NULL OR status = :status)
            """, nativeQuery = true)
    Page<OrderTransaction> searchPage(
            @Param("search") String search,
            @Param("category") String category,
            @Param("status") String status,
            Pageable pageable
    );
}
