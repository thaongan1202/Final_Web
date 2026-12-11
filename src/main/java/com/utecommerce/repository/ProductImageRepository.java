package com.utecommerce.repository;

import com.utecommerce.entity.ProductImage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProductImageRepository extends JpaRepository<ProductImage, Long> {

    List<ProductImage> findByProductIdOrderBySortOrderAscIdAsc(Long productId);

    Optional<ProductImage> findByIdAndProductId(Long id, Long productId);

    Optional<ProductImage> findByCloudinaryPublicId(String cloudinaryPublicId);

    long countByProductId(Long productId);

    boolean existsByProductIdAndIsPrimaryTrue(Long productId);

    @Query("SELECT COALESCE(MAX(i.sortOrder), 0) FROM ProductImage i WHERE i.product.id = :productId")
    Integer findMaxSortOrderByProductId(@Param("productId") Long productId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE ProductImage i SET i.isPrimary = false WHERE i.product.id = :productId")
    void clearPrimaryForProduct(@Param("productId") Long productId);

    @Query(value = "SELECT i FROM ProductImage i JOIN FETCH i.product p " +
                   "WHERE p.deletedAt IS NULL ORDER BY i.createdAt DESC, i.id DESC",
           countQuery = "SELECT COUNT(i) FROM ProductImage i JOIN i.product p WHERE p.deletedAt IS NULL")
    Page<ProductImage> findAllActiveProductImages(Pageable pageable);
}
