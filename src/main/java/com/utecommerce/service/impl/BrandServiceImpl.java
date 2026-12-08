package com.utecommerce.service.impl;

import com.utecommerce.dto.media.CloudinaryUploadResult;
import com.utecommerce.dto.product.BrandDTO;
import com.utecommerce.dto.product.BrandFormRequest;
import com.utecommerce.entity.Brand;
import com.utecommerce.exception.BusinessException;
import com.utecommerce.exception.ResourceNotFoundException;
import com.utecommerce.repository.BrandRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.service.BrandService;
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
public class BrandServiceImpl implements BrandService {

    private static final String CLOUDINARY_BRAND_FOLDER = "utecommerce/brands";

    private final BrandRepository brandRepository;
    private final ProductRepository productRepository;
    private final CloudinaryService cloudinaryService;
    private final TransactionTemplate transactionTemplate;

    @Override
    @Transactional(readOnly = true)
    public List<BrandDTO> getAllActiveBrands() {
        Map<Long, Long> counts = toCountMap(brandRepository.countActiveProductsByBrand());
        return brandRepository.findByActiveTrueAndDeletedAtIsNullOrderByNameAsc().stream()
                .map(b -> mapToDTO(b, counts.getOrDefault(b.getId(), 0L)))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<BrandDTO> getAllBrandsForAdmin() {
        Map<Long, Long> counts = toCountMap(brandRepository.countAllProductsByBrand());
        return brandRepository.findByDeletedAtIsNullOrderByNameAsc().stream()
                .map(b -> mapToDTO(b, counts.getOrDefault(b.getId(), 0L)))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Brand> findBySlug(String slug) {
        return brandRepository.findBySlugAndDeletedAtIsNull(slug);
    }

    @Override
    @Transactional(readOnly = true)
    public BrandFormRequest getBrandFormById(Long id) {
        Brand brand = brandRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thương hiệu với ID: " + id));
        return BrandFormRequest.builder()
                .id(brand.getId())
                .name(brand.getName())
                .slug(brand.getSlug())
                .description(brand.getDescription())
                .logoUrl(brand.getLogoUrl())
                .active(brand.getActive())
                .build();
    }

    @Override
    public BrandDTO createBrand(BrandFormRequest request, MultipartFile logoFile) {
        String normalizedSlug = resolveAndValidateSlug(request.getName(), request.getSlug(), null);

        CloudinaryUploadResult uploaded = null;
        if (logoFile != null && !logoFile.isEmpty()) {
            uploaded = cloudinaryService.uploadMedia(logoFile, CLOUDINARY_BRAND_FOLDER);
        }

        final CloudinaryUploadResult finalUpload = uploaded;
        try {
            return transactionTemplate.execute(status -> {
                if (brandRepository.existsBySlug(normalizedSlug)) {
                    throw new BusinessException("DUPLICATE_SLUG", "Slug thương hiệu đã tồn tại: " + normalizedSlug);
                }

                Brand brand = Brand.builder()
                        .name(request.getName().trim())
                        .slug(normalizedSlug)
                        .description(trimToNull(request.getDescription()))
                        .logoUrl(finalUpload != null ? finalUpload.getSecureUrl() : trimToNull(request.getLogoUrl()))
                        .cloudinaryPublicId(finalUpload != null ? finalUpload.getPublicId() : null)
                        .active(request.getActive() == null || request.getActive())
                        .build();

                Brand saved = brandRepository.save(brand);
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
    public BrandDTO updateBrand(Long id, BrandFormRequest request, MultipartFile logoFile) {
        String normalizedSlug = resolveAndValidateSlug(request.getName(), request.getSlug(), id);

        CloudinaryUploadResult uploaded = null;
        if (logoFile != null && !logoFile.isEmpty()) {
            uploaded = cloudinaryService.uploadMedia(logoFile, CLOUDINARY_BRAND_FOLDER);
        }

        final CloudinaryUploadResult finalUpload = uploaded;
        final String[] oldPublicIdHolder = new String[1];

        try {
            BrandDTO updated = transactionTemplate.execute(status -> {
                Brand brand = brandRepository.findByIdAndDeletedAtIsNull(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thương hiệu với ID: " + id));

                if (brandRepository.existsBySlugAndIdNot(normalizedSlug, id)) {
                    throw new BusinessException("DUPLICATE_SLUG", "Slug thương hiệu đã tồn tại: " + normalizedSlug);
                }

                brand.setName(request.getName().trim());
                brand.setSlug(normalizedSlug);
                brand.setDescription(trimToNull(request.getDescription()));
                brand.setActive(request.getActive() == null || request.getActive());

                if (finalUpload != null) {
                    oldPublicIdHolder[0] = brand.getCloudinaryPublicId();
                    brand.setLogoUrl(finalUpload.getSecureUrl());
                    brand.setCloudinaryPublicId(finalUpload.getPublicId());
                } else if (request.getLogoUrl() != null && !request.getLogoUrl().isBlank()) {
                    brand.setLogoUrl(request.getLogoUrl().trim());
                }

                Brand saved = brandRepository.save(brand);
                long count = productRepository.countByBrandIdAndDeletedAtIsNull(saved.getId());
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
    public void softDeleteBrand(Long id) {
        Brand brand = brandRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thương hiệu với ID: " + id));

        long productCount = productRepository.countByBrandIdAndDeletedAtIsNull(id);
        if (productCount > 0) {
            throw new BusinessException("BRAND_IN_USE",
                    "Không thể xóa thương hiệu vì vẫn còn " + productCount + " sản phẩm thuộc thương hiệu này.");
        }

        brand.setActive(false);
        brand.setDeletedAt(LocalDateTime.now());
        brandRepository.save(brand);
    }

    private String resolveAndValidateSlug(String name, String rawSlug, Long excludeId) {
        String slug = (rawSlug != null && !rawSlug.isBlank()) ? SlugUtil.toSlug(rawSlug) : SlugUtil.toSlug(name);
        if (slug.isBlank()) {
            throw new BusinessException("INVALID_SLUG", "Không thể tạo slug hợp lệ từ tên thương hiệu.");
        }
        boolean exists = excludeId == null
                ? brandRepository.existsBySlug(slug)
                : brandRepository.existsBySlugAndIdNot(slug, excludeId);
        if (exists) {
            throw new BusinessException("DUPLICATE_SLUG", "Slug thương hiệu đã tồn tại: " + slug);
        }
        return slug;
    }

    private BrandDTO mapToDTO(Brand brand, Long productCount) {
        return BrandDTO.builder()
                .id(brand.getId())
                .name(brand.getName())
                .slug(brand.getSlug())
                .description(brand.getDescription())
                .logoUrl(brand.getLogoUrl())
                .active(brand.getActive())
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
