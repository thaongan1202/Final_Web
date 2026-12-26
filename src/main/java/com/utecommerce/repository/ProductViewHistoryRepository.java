package com.utecommerce.repository;

import com.utecommerce.entity.ProductViewHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProductViewHistoryRepository extends JpaRepository<ProductViewHistory, Long> {
    Optional<ProductViewHistory> findByUserIdAndProductId(Long userId, Long productId);
    List<ProductViewHistory> findTop20ByUserIdOrderByViewedAtDesc(Long userId);

    @Query("SELECT v FROM ProductViewHistory v JOIN FETCH v.product p LEFT JOIN FETCH p.store s " +
           "WHERE v.user.id = :userId ORDER BY v.viewedAt DESC")
    List<ProductViewHistory> findByUserIdWithProduct(@Param("userId") Long userId);
}
