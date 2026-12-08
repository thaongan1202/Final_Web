package com.utecommerce.service.impl;

import com.utecommerce.dto.media.CloudinaryUploadResult;
import com.utecommerce.dto.product.CategoryDTO;
import com.utecommerce.dto.product.CategoryFormRequest;
import com.utecommerce.entity.Category;
import com.utecommerce.exception.BusinessException;
import com.utecommerce.exception.ResourceNotFoundException;
import com.utecommerce.repository.CategoryRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.service.CategoryService;
import com.utecommerce.service.CloudinaryService;
import com.utecommerce.util.SlugUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {

    private static final String CLOUDINARY_CATEGORY_FOLDER = "utecommerce/categories";

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final CloudinaryService cloudinaryService;
    private final TransactionTemplate transactionTemplate;

    @Override
    @Transactional(readOnly = true)
    public List<CategoryDTO> getAllActiveCategories() {
        Map<Long, Long> productCounts = toCountMap(categoryRepository.countActiveProductsByCategory());
        return categoryRepository.findByActiveTrueAndDeletedAtIsNullOrderByNameAsc().stream()
                .map(cat -> mapToDTO(cat, productCounts.getOrDefault(cat.getId(), 0L)))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<CategoryDTO> getAllCategoriesForAdmin() {
        Map<Long, Long> productCounts = toCountMap(categoryRepository.countAllProductsByCategory());
        return categoryRepository.findByDeletedAtIsNullOrderByNameAsc().stream()
                .map(cat -> mapToDTO(cat, productCounts.getOrDefault(cat.getId(), 0L)))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Category> findBySlug(String slug) {
        return categoryRepository.findBySlugAndDeletedAtIsNull(slug);
    }

    @Override
    @Transactional(readOnly = true)
    public CategoryFormRequest getCategoryFormById(Long id) {
        Category category = categoryRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục với ID: " + id));
        return CategoryFormRequest.builder()
                .id(category.getId())
                .name(category.getName())
                .slug(category.getSlug())
                .description(category.getDescription())
                .imageUrl(category.getImageUrl())
                .parentId(category.getParent() != null ? category.getParent().getId() : null)
                .active(category.getActive())
                .build();
    }

    @Override
    public CategoryDTO createCategory(CategoryFormRequest request, MultipartFile imageFile) {
        String normalizedSlug = resolveAndValidateSlug(request.getName(), request.getSlug(), null);

        CloudinaryUploadResult uploaded = null;
        if (imageFile != null && !imageFile.isEmpty()) {
            uploaded = cloudinaryService.uploadMedia(imageFile, CLOUDINARY_CATEGORY_FOLDER);
        }

        final CloudinaryUploadResult finalUpload = uploaded;
        try {
            return transactionTemplate.execute(status -> {
                if (categoryRepository.existsBySlug(normalizedSlug)) {
                    throw new BusinessException("DUPLICATE_SLUG", "Slug danh mục đã tồn tại: " + normalizedSlug);
                }

                Category parent = resolveParent(request.getParentId(), null);

                Category category = Category.builder()
                        .name(request.getName().trim())
                        .slug(normalizedSlug)
                        .description(trimToNull(request.getDescription()))
                        .imageUrl(finalUpload != null ? finalUpload.getSecureUrl() : trimToNull(request.getImageUrl()))
                        .cloudinaryPublicId(finalUpload != null ? finalUpload.getPublicId() : null)
                        .parent(parent)
                        .active(request.getActive() == null || request.getActive())
                        .build();

                Category saved = categoryRepository.save(category);
                return mapToDTO(saved, 0L);
            });
        } catch (RuntimeException e) {
            if (finalUpload != null) {
                cloudinaryService.deleteImage(finalUpload.getPublicId());
            }
            throw e;
        }
    }

    @Override
    public CategoryDTO updateCategory(Long id, CategoryFormRequest request, MultipartFile imageFile) {
        String normalizedSlug = resolveAndValidateSlug(request.getName(), request.getSlug(), id);

        CloudinaryUploadResult uploaded = null;
        if (imageFile != null && !imageFile.isEmpty()) {
            uploaded = cloudinaryService.uploadMedia(imageFile, CLOUDINARY_CATEGORY_FOLDER);
        }

        final CloudinaryUploadResult finalUpload = uploaded;
        final String[] oldPublicIdHolder = new String[1];

        try {
            CategoryDTO updated = transactionTemplate.execute(status -> {
                Category category = categoryRepository.findByIdAndDeletedAtIsNull(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục với ID: " + id));

                if (categoryRepository.existsBySlugAndIdNot(normalizedSlug, id)) {
                    throw new BusinessException("DUPLICATE_SLUG", "Slug danh mục đã tồn tại: " + normalizedSlug);
                }

                Category parent = resolveParent(request.getParentId(), id);

                category.setName(request.getName().trim());
                category.setSlug(normalizedSlug);
                category.setDescription(trimToNull(request.getDescription()));
                category.setParent(parent);
                category.setActive(request.getActive() == null || request.getActive());

                if (finalUpload != null) {
                    oldPublicIdHolder[0] = category.getCloudinaryPublicId();
                    category.setImageUrl(finalUpload.getSecureUrl());
                    category.setCloudinaryPublicId(finalUpload.getPublicId());
                } else if (request.getImageUrl() != null && !request.getImageUrl().isBlank()) {
                    category.setImageUrl(request.getImageUrl().trim());
                }

                Category saved = categoryRepository.save(category);
                long count = productRepository.countByCategoryIdAndDeletedAtIsNull(saved.getId());
                return mapToDTO(saved, count);
            });

            if (oldPublicIdHolder[0] != null) {
                cloudinaryService.deleteImage(oldPublicIdHolder[0]);
            }
            return updated;
        } catch (RuntimeException e) {
            if (finalUpload != null) {
                cloudinaryService.deleteImage(finalUpload.getPublicId());
            }
            throw e;
        }
    }

    @Override
    @Transactional
    public void softDeleteCategory(Long id) {
        Category category = categoryRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy danh mục với ID: " + id));

        long productCount = productRepository.countByCategoryIdAndDeletedAtIsNull(id);
        if (productCount > 0) {
            throw new BusinessException("CATEGORY_IN_USE",
                    "Không thể xóa danh mục vì vẫn còn " + productCount + " sản phẩm thuộc danh mục này.");
        }

        if (categoryRepository.existsByParentIdAndDeletedAtIsNull(id)) {
            throw new BusinessException("CATEGORY_HAS_CHILDREN",
                    "Không thể xóa danh mục vì vẫn còn danh mục con đang hoạt động.");
        }

        category.setActive(false);
        category.setDeletedAt(LocalDateTime.now());
        categoryRepository.save(category);
    }

    @Override
    @Transactional
    public Category save(Category category) {
        return categoryRepository.save(category);
    }

    private String resolveAndValidateSlug(String name, String rawSlug, Long excludeId) {
        String slug = (rawSlug != null && !rawSlug.isBlank()) ? SlugUtil.toSlug(rawSlug) : SlugUtil.toSlug(name);
        if (slug.isBlank()) {
            throw new BusinessException("INVALID_SLUG", "Không thể tạo slug hợp lệ từ tên danh mục.");
        }
        boolean exists = excludeId == null
                ? categoryRepository.existsBySlug(slug)
                : categoryRepository.existsBySlugAndIdNot(slug, excludeId);
        if (exists) {
            throw new BusinessException("DUPLICATE_SLUG", "Slug danh mục đã tồn tại: " + slug);
        }
        return slug;
    }

    private Category resolveParent(Long parentId, Long currentCategoryId) {
        if (parentId == null) {
            return null;
        }
        if (currentCategoryId != null && currentCategoryId.equals(parentId)) {
            throw new BusinessException("INVALID_PARENT", "Danh mục không thể là danh mục cha của chính nó.");
        }
        Category parent = categoryRepository.findByIdAndDeletedAtIsNull(parentId)
                .orElseThrow(() -> new BusinessException("PARENT_NOT_FOUND", "Danh mục cha không tồn tại."));

        // Kiểm tra tránh vòng lặp cha-con
        Category cursor = parent.getParent();
        while (cursor != null) {
            if (currentCategoryId != null && currentCategoryId.equals(cursor.getId())) {
                throw new BusinessException("INVALID_PARENT", "Không thể chọn danh mục con làm danh mục cha.");
            }
            cursor = cursor.getParent();
        }
        return parent;
    }

    private CategoryDTO mapToDTO(Category cat, Long productCount) {
        return CategoryDTO.builder()
                .id(cat.getId())
                .name(cat.getName())
                .slug(cat.getSlug())
                .description(cat.getDescription())
                .imageUrl(cat.getImageUrl())
                .parentId(cat.getParent() != null ? cat.getParent().getId() : null)
                .parentName(cat.getParent() != null ? cat.getParent().getName() : null)
                .active(cat.getActive())
                .productCount(productCount)
                .build();
    }

    private Map<Long, Long> toCountMap(List<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            if (row[0] != null && row[1] != null) {
                map.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
            }
        }
        return map;
    }

    private String trimToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
