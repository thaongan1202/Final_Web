package com.utecommerce.service;

import com.utecommerce.dto.product.CategoryDTO;
import com.utecommerce.dto.product.CategoryFormRequest;
import com.utecommerce.entity.Category;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Optional;

public interface CategoryService {

    List<CategoryDTO> getAllActiveCategories();

    List<CategoryDTO> getAllCategoriesForAdmin();

    Optional<Category> findBySlug(String slug);

    CategoryFormRequest getCategoryFormById(Long id);

    CategoryDTO createCategory(CategoryFormRequest request, MultipartFile imageFile);

    CategoryDTO updateCategory(Long id, CategoryFormRequest request, MultipartFile imageFile);

    void softDeleteCategory(Long id);

    Category save(Category category);
}
