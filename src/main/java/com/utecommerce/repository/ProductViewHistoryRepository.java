package com.utecommerce.repository;

import com.utecommerce.entity.ProductViewHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProductViewHistoryRepository extends JpaRepository<ProductViewHistory, Long> {
    Optional<ProductViewHistory> findByUserIdAndProductId(Long userId, Long productId);
    List<ProductViewHistory> findTop20ByUserIdOrderByViewedAtDesc(Long userId);
}
