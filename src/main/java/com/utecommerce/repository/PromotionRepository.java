package com.utecommerce.repository;

import com.utecommerce.entity.Promotion;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface PromotionRepository extends JpaRepository<Promotion, Long> {
    Optional<Promotion> findByCodeAndActiveTrue(String code);
    Optional<Promotion> findByCodeIgnoreCase(String code);
    boolean existsByCode(String code);
    boolean existsByCodeIgnoreCase(String code);
    Page<Promotion> findByScopeOrderByCreatedAtDesc(Promotion.PromotionScope scope, Pageable pageable);
    Page<Promotion> findByStoreIdOrderByCreatedAtDesc(Long storeId, Pageable pageable);

    /** Các chiến dịch ưu đãi toàn sàn đang chạy & được Admin ghim lên Hero Trang chủ. */
    @Query("SELECT DISTINCT p FROM Promotion p LEFT JOIN FETCH p.featuredProducts " +
           "WHERE p.scope = com.utecommerce.entity.Promotion.PromotionScope.PLATFORM " +
           "AND p.active = true AND p.featuredOnHome = true " +
           "AND p.startsAt <= :now AND p.endsAt >= :now " +
           "AND (p.usageLimit IS NULL OR p.usageCount < p.usageLimit) " +
           "ORDER BY p.endsAt ASC, p.id DESC")
    List<Promotion> findActiveHomeBannerCampaigns(@Param("now") LocalDateTime now);

    /** Voucher đang hiệu lực: của sàn và của các Shop có trong giỏ. */
    @Query("SELECT p FROM Promotion p LEFT JOIN FETCH p.store s WHERE p.active = true " +
           "AND p.startsAt <= :now AND p.endsAt >= :now " +
           "AND (p.usageLimit IS NULL OR p.usageCount < p.usageLimit) " +
           "AND (p.scope = com.utecommerce.entity.Promotion.PromotionScope.PLATFORM OR s.id IN :storeIds) " +
           "ORDER BY p.endsAt")
    List<Promotion> findUsable(@Param("now") LocalDateTime now, @Param("storeIds") List<Long> storeIds);

    /** Dùng 1 lượt voucher, atomic để không vượt usageLimit. Trả về 0 nếu đã hết lượt. */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE Promotion p SET p.usageCount = p.usageCount + 1 WHERE p.code = :code AND p.active = true " +
           "AND (p.usageLimit IS NULL OR p.usageCount < p.usageLimit)")
    int consumeUsage(@Param("code") String code);

    @Modifying(flushAutomatically = true)
    @Query("UPDATE Promotion p SET p.usageCount = p.usageCount - 1 WHERE p.code = :code AND p.usageCount > 0")
    int releaseUsage(@Param("code") String code);
}
