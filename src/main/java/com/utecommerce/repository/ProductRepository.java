package com.utecommerce.repository;

import com.utecommerce.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    Optional<Product> findBySlug(String slug);

    Optional<Product> findBySlugAndDeletedAtIsNull(String slug);

    Optional<Product> findBySlugAndStatusAndDeletedAtIsNull(String slug, Product.ProductStatus status);

    Optional<Product> findByIdAndDeletedAtIsNull(Long id);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    List<Product> findByIsFeaturedTrueAndStatus(Product.ProductStatus status);

    List<Product> findByIsFeaturedTrueAndStatusAndDeletedAtIsNull(Product.ProductStatus status);

    Page<Product> findByStatus(Product.ProductStatus status, Pageable pageable);

    Page<Product> findByStatusAndDeletedAtIsNull(Product.ProductStatus status, Pageable pageable);

    Page<Product> findByCategoryIdAndStatus(Long categoryId, Product.ProductStatus status, Pageable pageable);

    Page<Product> findByCategoryIdAndStatusAndDeletedAtIsNull(Long categoryId, Product.ProductStatus status, Pageable pageable);

    long countByCategoryIdAndDeletedAtIsNull(Long categoryId);

    long countByBrandIdAndDeletedAtIsNull(Long brandId);

    long countByDeletedAtIsNull();

    List<Product> findByDeletedAtIsNullOrderByNameAsc();

    @Query("SELECT p FROM Product p WHERE p.status = com.utecommerce.entity.Product.ProductStatus.ACTIVE " +
           "AND p.deletedAt IS NULL AND (" +
           "LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(p.shortDescription) LIKE LOWER(CONCAT('%', :keyword, '%')) OR " +
           "LOWER(p.description) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    Page<Product> searchProducts(@Param("keyword") String keyword, Pageable pageable);

    @Query("SELECT p FROM Product p WHERE p.status = com.utecommerce.entity.Product.ProductStatus.ACTIVE " +
           "AND p.deletedAt IS NULL AND p.category.id = :categoryId AND p.id <> :excludeId " +
           "ORDER BY p.createdAt DESC")
    List<Product> findRelatedProducts(@Param("categoryId") Long categoryId,
                                      @Param("excludeId") Long excludeId,
                                      Pageable pageable);
}
