package com.utecommerce.repository;

import com.utecommerce.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CategoryRepository extends JpaRepository<Category, Long> {

    List<Category> findAllByOrderByNameAsc();

    boolean existsByNameIgnoreCase(String name);

    Optional<Category> findBySlug(String slug);

    Optional<Category> findBySlugAndDeletedAtIsNull(String slug);

    Optional<Category> findByIdAndDeletedAtIsNull(Long id);

    List<Category> findByActiveTrue();

    List<Category> findByActiveTrueAndDeletedAtIsNullOrderByNameAsc();

    List<Category> findByDeletedAtIsNullOrderByNameAsc();

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    boolean existsByParentIdAndDeletedAtIsNull(Long parentId);

    @Query("SELECT p.category.id, COUNT(p.id) FROM Product p " +
           "WHERE p.category IS NOT NULL AND p.status = com.utecommerce.entity.Product.ProductStatus.ACTIVE " +
           "AND p.deletedAt IS NULL GROUP BY p.category.id")
    List<Object[]> countActiveProductsByCategory();

    @Query("SELECT p.category.id, COUNT(p.id) FROM Product p " +
           "WHERE p.category IS NOT NULL AND p.deletedAt IS NULL GROUP BY p.category.id")
    List<Object[]> countAllProductsByCategory();
}
