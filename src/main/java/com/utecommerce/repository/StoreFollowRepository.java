package com.utecommerce.repository;

import com.utecommerce.entity.StoreFollow;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StoreFollowRepository extends JpaRepository<StoreFollow, Long> {
    List<StoreFollow> findByUserIdOrderByCreatedAtDesc(Long userId);

    @Query("SELECT f FROM StoreFollow f JOIN FETCH f.store s WHERE f.user.id = :userId ORDER BY f.createdAt DESC")
    List<StoreFollow> findByUserIdWithStore(@Param("userId") Long userId);

    boolean existsByUserIdAndStoreId(Long userId, Long storeId);
    void deleteByUserIdAndStoreId(Long userId, Long storeId);
    long countByStoreId(Long storeId);
}
