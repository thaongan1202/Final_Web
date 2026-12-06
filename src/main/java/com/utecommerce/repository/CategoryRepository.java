package com.utecommerce.repository;

import com.utecommerce.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CategoryRepository extends JpaRepository<Category, Long> {
    Optional<Category> findBySlug(String slug);
    List<Category> findByActiveTrue();
    List<Category> findAllByOrderByNameAsc();
    boolean existsBySlug(String slug);
    boolean existsByNameIgnoreCase(String name);
}

