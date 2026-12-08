package com.utecommerce.repository;

import com.utecommerce.entity.Brand;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BrandRepository extends JpaRepository<Brand, Long> {

    Optional<Brand> findBySlug(String slug);

    Optional<Brand> findBySlugAndDeletedAtIsNull(String slug);

    Optional<Brand> findByIdAndDeletedAtIsNull(Long id);

    List<Brand> findByActiveTrue();

    List<Brand> findByActiveTrueAndDeletedAtIsNullOrderByNameAsc();

    List<Brand> findByDeletedAtIsNullOrderByNameAsc();

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    @Query("SELECT p.brand.id, COUNT(p.id) FROM Product p " +
           "WHERE p.brand IS NOT NULL AND p.status = com.utecommerce.entity.Product.ProductStatus.ACTIVE " +
           "AND p.deletedAt IS NULL GROUP BY p.brand.id")
    List<Object[]> countActiveProductsByBrand();

    @Query("SELECT p.brand.id, COUNT(p.id) FROM Product p " +
           "WHERE p.brand IS NOT NULL AND p.deletedAt IS NULL GROUP BY p.brand.id")
    List<Object[]> countAllProductsByBrand();
}
