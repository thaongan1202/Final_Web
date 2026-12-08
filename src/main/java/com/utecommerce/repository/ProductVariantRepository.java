package com.utecommerce.repository;

import com.utecommerce.entity.ProductVariant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProductVariantRepository extends JpaRepository<ProductVariant, Long> {

    Optional<ProductVariant> findBySku(String sku);

    Optional<ProductVariant> findByIdAndProductId(Long id, Long productId);

    List<ProductVariant> findByProductIdOrderBySizeAscColorAscIdAsc(Long productId);

    List<ProductVariant> findByProductIdAndActiveTrue(Long productId);

    List<ProductVariant> findByIdIn(Collection<Long> ids);

    boolean existsBySku(String sku);

    boolean existsBySkuIgnoreCase(String sku);

    boolean existsBySkuIgnoreCaseAndIdNot(String sku, Long id);

    @Query("SELECT DISTINCT v.size FROM ProductVariant v " +
           "JOIN v.product p " +
           "WHERE v.active = true AND v.size IS NOT NULL AND v.size <> '' " +
           "AND p.status = com.utecommerce.entity.Product.ProductStatus.ACTIVE AND p.deletedAt IS NULL " +
           "ORDER BY v.size ASC")
    List<String> findDistinctActiveSizes();

    @Query("SELECT DISTINCT v.color FROM ProductVariant v " +
           "JOIN v.product p " +
           "WHERE v.active = true AND v.color IS NOT NULL AND v.color <> '' " +
           "AND p.status = com.utecommerce.entity.Product.ProductStatus.ACTIVE AND p.deletedAt IS NULL " +
           "ORDER BY v.color ASC")
    List<String> findDistinctActiveColors();

    @Query(value = "SELECT v FROM ProductVariant v JOIN FETCH v.product p " +
                   "WHERE v.active = true AND p.deletedAt IS NULL AND v.stockQuantity <= :threshold " +
                   "ORDER BY v.stockQuantity ASC, p.name ASC",
           countQuery = "SELECT COUNT(v) FROM ProductVariant v JOIN v.product p " +
                        "WHERE v.active = true AND p.deletedAt IS NULL AND v.stockQuantity <= :threshold")
    Page<ProductVariant> findLowStockVariants(@Param("threshold") int threshold, Pageable pageable);

    @Query("SELECT COUNT(v) FROM ProductVariant v JOIN v.product p " +
           "WHERE v.active = true AND p.deletedAt IS NULL AND v.stockQuantity <= :threshold")
    long countLowStockVariants(@Param("threshold") int threshold);

    @Query("SELECT COUNT(oi) > 0 FROM OrderItem oi WHERE oi.variant.id = :variantId")
    boolean isReferencedInOrders(@Param("variantId") Long variantId);

    @Query("SELECT COUNT(ci) > 0 FROM CartItem ci WHERE ci.variant.id = :variantId")
    boolean isReferencedInCarts(@Param("variantId") Long variantId);

    /**
     * Trừ tồn kho atomic chống bán vượt tồn kho (overselling).
     * Trả về 1 nếu thành công, 0 nếu không đủ tồn kho hoặc biến thể/sản phẩm không còn bán.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE ProductVariant v " +
           "SET v.stockQuantity = v.stockQuantity - :quantity, v.version = COALESCE(v.version, 0) + 1 " +
           "WHERE v.id = :variantId AND v.active = true AND v.stockQuantity >= :quantity " +
           "AND EXISTS (SELECT 1 FROM Product p WHERE p.id = v.product.id " +
           "AND p.status = com.utecommerce.entity.Product.ProductStatus.ACTIVE AND p.deletedAt IS NULL)")
    int decrementStockAtomically(@Param("variantId") Long variantId, @Param("quantity") int quantity);

    /**
     * Hoàn tồn kho atomic khi hủy đơn hợp lệ.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE ProductVariant v " +
           "SET v.stockQuantity = v.stockQuantity + :quantity, v.version = COALESCE(v.version, 0) + 1 " +
           "WHERE v.id = :variantId")
    int restoreStockAtomically(@Param("variantId") Long variantId, @Param("quantity") int quantity);
}
