package com.utecommerce.repository;

import com.utecommerce.entity.Promotion;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PromotionRepository extends JpaRepository<Promotion, Long> {
    Optional<Promotion> findByCodeAndActiveTrue(String code);
    boolean existsByCode(String code);
    boolean existsByCodeIgnoreCase(String code);
    Page<Promotion> findByScopeOrderByCreatedAtDesc(Promotion.PromotionScope scope, Pageable pageable);
    Page<Promotion> findByStoreIdOrderByCreatedAtDesc(Long storeId, Pageable pageable);
}

