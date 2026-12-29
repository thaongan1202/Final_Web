package com.utecommerce.repository;

import com.utecommerce.entity.WalletTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, Long> {
    @EntityGraph(attributePaths = "order")
    List<WalletTransaction> findByUserIdOrderByCreatedAtDesc(Long userId);
    Page<WalletTransaction> findByStoreIdOrderByCreatedAtDesc(Long storeId, Pageable pageable);
}
