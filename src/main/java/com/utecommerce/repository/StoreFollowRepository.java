package com.utecommerce.repository;

import com.utecommerce.entity.StoreFollow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StoreFollowRepository extends JpaRepository<StoreFollow, Long> {
    List<StoreFollow> findByUserIdOrderByCreatedAtDesc(Long userId);
    boolean existsByUserIdAndStoreId(Long userId, Long storeId);
    long countByStoreId(Long storeId);
}
