package com.utecommerce.service.impl;

import com.utecommerce.dto.product.ProductDTO;
import com.utecommerce.dto.product.ProductFormRequest;
import com.utecommerce.dto.product.ProductImageDTO;
import com.utecommerce.dto.product.ProductSearchFilter;
import com.utecommerce.dto.product.ProductVariantDTO;
import com.utecommerce.entity.Brand;
import com.utecommerce.entity.Category;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductImage;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.exception.BusinessException;
import com.utecommerce.exception.ResourceNotFoundException;
import com.utecommerce.repository.BrandRepository;
import com.utecommerce.repository.CategoryRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.ProductSpecification;
import com.utecommerce.repository.ProductVariantRepository;
import com.utecommerce.service.ProductService;
import com.utecommerce.util.SlugUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;
    private final ProductVariantRepository productVariantRepository;

    @Override
    @Transactional(readOnly = true)
    public List<ProductDTO> getFeaturedProducts() {
        return productRepository.findByIsFeaturedTrueAndStatusAndDeletedAtIsNull(Product.ProductStatus.ACTIVE).stream()
                .map(p -> mapToDTO(p, true))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductDTO> getAllProducts(Pageable pageable) {
        return productRepository.findByStatusAndDeletedAtIsNull(Product.ProductStatus.ACTIVE, pageable)
                .map(p -> mapToDTO(p, true));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductDTO> searchProducts(String keyword, Pageable pageable) {
        return productRepository.searchProducts(keyword, pageable)
                .map(p -> mapToDTO(p, true));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductDTO> getProductsByCategory(Long categoryId, Pageable pageable) {
        return productRepository.findByCategoryIdAndStatusAndDeletedAtIsNull(categoryId, Product.ProductStatus.ACTIVE, pageable)
                .map(p -> mapToDTO(p, true));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductDTO> discoverProducts(ProductSearchFilter filter, Pageable pageable) {
        validateSearchFilter(filter);
        return productRepository.findAll(ProductSpecification.publicDiscovery(filter), pageable)
                .map(p -> mapToDTO(p, true));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ProductDTO> getProductBySlug(String slug) {
        return getPublicProductBySlug(slug);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ProductDTO> getPublicProductBySlug(String slug) {
        return productRepository.findBySlugAndStatusAndDeletedAtIsNull(slug, Product.ProductStatus.ACTIVE)
                .map(p -> mapToDTO(p, true));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductDTO> getRelatedProducts(Long categoryId, Long excludeProductId, int limit) {
        if (categoryId == null || limit <= 0) {
            return Collections.emptyList();
        }
        return productRepository.findRelatedProducts(categoryId, excludeProductId, PageRequest.of(0, limit)).stream()
                .map(p -> mapToDTO(p, true))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getAvailableFilterSizes() {
        return productVariantRepository.findDistinctActiveSizes();
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getAvailableFilterColors() {
        return productVariantRepository.findDistinctActiveColors();
    }


    @Override
    @Transactional(readOnly = true)
    public Page<ProductDTO> getAdminProducts(
            String keyword,
            Long categoryId,
            Long brandId,
            Product.ProductStatus status,
            Pageable pageable
    ) {
        return productRepository.findAll(
                ProductSpecification.adminFilter(keyword, categoryId, brandId, status),
                pageable
        ).map(p -> mapToDTO(p, false));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductDTO> getAllProductsForAdminSelect() {
        return productRepository.findByDeletedAtIsNullOrderByNameAsc().stream()
                .map(p -> ProductDTO.builder()
                        .id(p.getId())
                        .name(p.getName())
                        .slug(p.getSlug())
                        .status(p.getStatus().name())
                        .build())
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public ProductDTO getProductDetailForAdmin(Long id) {
        Product product = productRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm với ID: " + id));
        return mapToDTO(product, false);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductFormRequest getProductFormById(Long id) {
        Product product = productRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm với ID: " + id));
        return ProductFormRequest.builder()
                .id(product.getId())
                .name(product.getName())
                .slug(product.getSlug())
                .shortDescription(product.getShortDescription())
                .description(product.getDescription())
                .basePrice(product.getBasePrice())
                .originalPrice(product.getOriginalPrice())
                .categoryId(product.getCategory() != null ? product.getCategory().getId() : null)
                .brandId(product.getBrand() != null ? product.getBrand().getId() : null)
                .status(product.getStatus())
                .isFeatured(product.getIsFeatured())
                .build();
    }

    @Override
    @Transactional
    public ProductDTO createProduct(ProductFormRequest request) {
        validateProductPrices(request.getBasePrice(), request.getOriginalPrice());

        String normalizedSlug = resolveAndValidateSlug(request.getName(), request.getSlug(), null);
        Category category = resolveCategory(request.getCategoryId());
        Brand brand = resolveBrand(request.getBrandId());

        Product product = Product.builder()
                .name(request.getName().trim())
                .slug(normalizedSlug)
                .shortDescription(trimToNull(request.getShortDescription()))
                .description(trimToNull(request.getDescription()))
                .basePrice(request.getBasePrice())
                .originalPrice(request.getOriginalPrice())
                .category(category)
                .brand(brand)
                .status(request.getStatus() != null ? request.getStatus() : Product.ProductStatus.ACTIVE)
                .isFeatured(Boolean.TRUE.equals(request.getIsFeatured()))
                .build();

        // Tùy chọn tạo nhanh 1 biến thể đầu tiên ngay khi thêm mới sản phẩm
        if (request.getInitialSku() != null && !request.getInitialSku().isBlank()) {
            String normalizedSku = request.getInitialSku().trim().toUpperCase(Locale.ROOT);
            if (productVariantRepository.existsBySkuIgnoreCase(normalizedSku)) {
                throw new BusinessException("DUPLICATE_SKU", "Mã SKU đã tồn tại: " + normalizedSku);
            }
            int stock = request.getInitialStock() != null ? request.getInitialStock() : 0;
            if (stock < 0) {
                throw new BusinessException("INVALID_STOCK", "Số lượng tồn kho không được âm.");
            }
            ProductVariant initialVariant = ProductVariant.builder()
                    .product(product)
                    .sku(normalizedSku)
                    .size(request.getInitialSize() != null && !request.getInitialSize().isBlank()
                            ? request.getInitialSize().trim().toUpperCase(Locale.ROOT) : "M")
                    .color(request.getInitialColor() != null && !request.getInitialColor().isBlank()
                            ? request.getInitialColor().trim() : "Mặc định")
                    .price(request.getBasePrice())
                    .stockQuantity(stock)
                    .active(true)
                    .build();
            product.getVariants().add(initialVariant);
        }

        Product saved = productRepository.save(product);
        return mapToDTO(saved, false);
    }

    @Override
    @Transactional
    public ProductDTO updateProduct(Long id, ProductFormRequest request) {
        validateProductPrices(request.getBasePrice(), request.getOriginalPrice());

        Product product = productRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm với ID: " + id));

        String normalizedSlug = resolveAndValidateSlug(request.getName(), request.getSlug(), id);
        Category category = resolveCategory(request.getCategoryId());
        Brand brand = resolveBrand(request.getBrandId());

        product.setName(request.getName().trim());
        product.setSlug(normalizedSlug);
        product.setShortDescription(trimToNull(request.getShortDescription()));
        product.setDescription(trimToNull(request.getDescription()));
        product.setBasePrice(request.getBasePrice());
        product.setOriginalPrice(request.getOriginalPrice());
        product.setCategory(category);
        product.setBrand(brand);
        product.setStatus(request.getStatus() != null ? request.getStatus() : product.getStatus());
        product.setIsFeatured(Boolean.TRUE.equals(request.getIsFeatured()));

        Product saved = productRepository.save(product);
        return mapToDTO(saved, false);
    }

    @Override
    @Transactional
    public void updateProductStatus(Long id, Product.ProductStatus status) {
        if (status == null) {
            throw new BusinessException("INVALID_STATUS", "Trạng thái sản phẩm không hợp lệ.");
        }
        Product product = productRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm với ID: " + id));
        product.setStatus(status);
        productRepository.save(product);
    }

    @Override
    @Transactional
    public void softDeleteProduct(Long id) {
        Product product = productRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm với ID: " + id));

        product.setDeletedAt(LocalDateTime.now());
        product.setStatus(Product.ProductStatus.INACTIVE);
        product.setIsFeatured(false);
        if (product.getVariants() != null) {
            product.getVariants().forEach(v -> v.setActive(false));
        }
        productRepository.save(product);
    }

    @Override
    @Transactional
    public Product save(Product product) {
        return productRepository.save(product);
    }


    private void validateSearchFilter(ProductSearchFilter filter) {
        if (filter == null) {
            return;
        }
        if (filter.getMinPrice() != null && filter.getMinPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("INVALID_FILTER", "Giá tối thiểu không được âm.");
        }
        if (filter.getMaxPrice() != null && filter.getMaxPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("INVALID_FILTER", "Giá tối đa không được âm.");
        }
        if (filter.getMinPrice() != null && filter.getMaxPrice() != null
                && filter.getMinPrice().compareTo(filter.getMaxPrice()) > 0) {
            throw new BusinessException("INVALID_FILTER", "Giá tối thiểu không được lớn hơn giá tối đa.");
        }
    }

    private void validateProductPrices(BigDecimal basePrice, BigDecimal originalPrice) {
        if (basePrice == null || basePrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("INVALID_PRICE", "Giá bán sản phẩm phải lớn hơn 0.");
        }
        if (originalPrice != null) {
            if (originalPrice.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException("INVALID_PRICE", "Giá gốc phải lớn hơn 0.");
            }
            if (originalPrice.compareTo(basePrice) < 0) {
                throw new BusinessException("INVALID_PRICE", "Giá gốc không được nhỏ hơn giá bán hiện tại.");
            }
        }
    }

    private String resolveAndValidateSlug(String name, String rawSlug, Long excludeId) {
        String slug = (rawSlug != null && !rawSlug.isBlank()) ? SlugUtil.toSlug(rawSlug) : SlugUtil.toSlug(name);
        if (slug.isBlank()) {
            throw new BusinessException("INVALID_SLUG", "Không thể tạo slug hợp lệ từ tên sản phẩm.");
        }
        boolean exists = excludeId == null
                ? productRepository.existsBySlug(slug)
                : productRepository.existsBySlugAndIdNot(slug, excludeId);
        if (exists) {
            throw new BusinessException("DUPLICATE_SLUG", "Slug sản phẩm đã tồn tại: " + slug);
        }
        return slug;
    }

    private Category resolveCategory(Long categoryId) {
        if (categoryId == null) {
            throw new BusinessException("CATEGORY_REQUIRED", "Vui lòng chọn danh mục cho sản phẩm.");
        }
        return categoryRepository.findByIdAndDeletedAtIsNull(categoryId)
                .orElseThrow(() -> new BusinessException("CATEGORY_NOT_FOUND", "Danh mục không tồn tại hoặc đã bị xóa."));
    }

    private Brand resolveBrand(Long brandId) {
        if (brandId == null) {
            return null;
        }
        return brandRepository.findByIdAndDeletedAtIsNull(brandId)
                .orElseThrow(() -> new BusinessException("BRAND_NOT_FOUND", "Thương hiệu không tồn tại hoặc đã bị xóa."));
    }

    private ProductDTO mapToDTO(Product product, boolean publicOnlyVariants) {
        List<ProductImageDTO> imageDTOs = product.getImages() == null
                ? Collections.emptyList()
                : product.getImages().stream()
                .sorted(Comparator
                        .comparing((ProductImage img) -> !Boolean.TRUE.equals(img.getIsPrimary()))
                        .thenComparing(img -> img.getSortOrder() != null ? img.getSortOrder() : Integer.MAX_VALUE)
                        .thenComparing(img -> img.getId() != null ? img.getId() : Long.MAX_VALUE))
                .map(img -> ProductImageDTO.builder()
                        .id(img.getId())
                        .productId(product.getId())
                        .productName(product.getName())
                        .productSlug(product.getSlug())
                        .cloudinaryPublicId(img.getCloudinaryPublicId())
                        .secureUrl(img.getSecureUrl())
                        .altText(img.getAltText())
                        .sortOrder(img.getSortOrder())
                        .isPrimary(img.getIsPrimary())
                        .build())
                .collect(Collectors.toList());

        String primaryImg = imageDTOs.isEmpty() ? null : imageDTOs.get(0).getSecureUrl();

        List<ProductVariant> sourceVariants = product.getVariants() == null
                ? Collections.emptyList()
                : product.getVariants();

        List<ProductVariantDTO> variantDTOs = sourceVariants.stream()
                .filter(v -> !publicOnlyVariants || Boolean.TRUE.equals(v.getActive()))
                .sorted(Comparator
                        .comparingInt((ProductVariant v) -> sizeSortOrder(v.getSize()))
                        .thenComparing(v -> v.getColor() != null ? v.getColor() : "")
                        .thenComparing(v -> v.getId() != null ? v.getId() : Long.MAX_VALUE))
                .map(v -> ProductVariantDTO.builder()
                        .id(v.getId())
                        .productId(product.getId())
                        .productName(product.getName())
                        .productSlug(product.getSlug())
                        .sku(v.getSku())
                        .size(v.getSize())
                        .color(v.getColor())
                        .imageUrl(v.getImageUrl())
                        .price(v.getPrice())
                        .stockQuantity(v.getStockQuantity())
                        .active(v.getActive())
                        .version(v.getVersion())
                        .build())
                .collect(Collectors.toList());

        List<ProductVariant> activeVariants = sourceVariants.stream()
                .filter(v -> Boolean.TRUE.equals(v.getActive()))
                .sorted(Comparator
                        .comparingInt((ProductVariant v) -> sizeSortOrder(v.getSize()))
                        .thenComparing(v -> v.getColor() != null ? v.getColor() : "")
                        .thenComparing(v -> v.getId() != null ? v.getId() : Long.MAX_VALUE))
                .collect(Collectors.toList());

        int totalStock = activeVariants.stream()
                .mapToInt(v -> v.getStockQuantity() != null ? v.getStockQuantity() : 0)
                .sum();

        Set<String> sizes = new LinkedHashSet<>();
        Set<String> colors = new LinkedHashSet<>();
        Map<String, String> colorImages = new LinkedHashMap<>();
        BigDecimal minPrice = null;
        BigDecimal maxPrice = null;

        for (ProductVariant v : activeVariants) {
            if (v.getSize() != null && !v.getSize().isBlank()) {
                sizes.add(v.getSize());
            }
            if (v.getColor() != null && !v.getColor().isBlank()) {
                colors.add(v.getColor());
                if (v.getImageUrl() != null && !v.getImageUrl().isBlank()) {
                    colorImages.putIfAbsent(v.getColor(), v.getImageUrl());
                }
            }
            if (v.getPrice() != null) {
                minPrice = (minPrice == null || v.getPrice().compareTo(minPrice) < 0) ? v.getPrice() : minPrice;
                maxPrice = (maxPrice == null || v.getPrice().compareTo(maxPrice) > 0) ? v.getPrice() : maxPrice;
            }
        }
        if (primaryImg != null) {
            for (String c : colors) {
                colorImages.putIfAbsent(c, primaryImg);
            }
        }

        // Deduplicated gallery thumbnails (strip ?query so w=700 vs w=800&q=85 never duplicate!)
        List<ProductDTO.GalleryThumb> galleryThumbnails = new java.util.ArrayList<>();
        Set<String> seenBaseUrls = new LinkedHashSet<>();
        for (Map.Entry<String, String> entry : colorImages.entrySet()) {
            String url = entry.getValue();
            if (url != null && !url.isBlank() && seenBaseUrls.add(normalizeImageKey(url))) {
                galleryThumbnails.add(new ProductDTO.GalleryThumb(
                        url,
                        product.getName() + " - " + entry.getKey(),
                        entry.getKey()
                ));
            }
        }
        for (ProductImageDTO img : imageDTOs) {
            String url = img.getSecureUrl();
            if (url != null && !url.isBlank() && seenBaseUrls.add(normalizeImageKey(url))) {
                galleryThumbnails.add(new ProductDTO.GalleryThumb(
                        url,
                        img.getAltText() != null ? img.getAltText() : product.getName(),
                        null
                ));
            }
        }

        if (minPrice == null) {
            minPrice = product.getBasePrice();
            maxPrice = product.getBasePrice();
        }

        Integer discountPercent = null;
        if (product.getOriginalPrice() != null
                && product.getBasePrice() != null
                && product.getOriginalPrice().compareTo(product.getBasePrice()) > 0) {
            BigDecimal diff = product.getOriginalPrice().subtract(product.getBasePrice());
            discountPercent = diff.multiply(BigDecimal.valueOf(100))
                    .divide(product.getOriginalPrice(), 0, RoundingMode.HALF_UP)
                    .intValue();
        }

        return ProductDTO.builder()
                .id(product.getId())
                .name(product.getName())
                .slug(product.getSlug())
                .shortDescription(product.getShortDescription())
                .description(product.getDescription())
                .basePrice(product.getBasePrice())
                .originalPrice(product.getOriginalPrice())
                .categoryId(product.getCategory() != null ? product.getCategory().getId() : null)
                .categoryName(product.getCategory() != null ? product.getCategory().getName() : null)
                .brandId(product.getBrand() != null ? product.getBrand().getId() : null)
                .brandName(product.getBrand() != null ? product.getBrand().getName() : null)
                .storeId(product.getStore() != null ? product.getStore().getId() : null)
                .storeName(product.getStore() != null ? product.getStore().getName() : null)
                .storeSlug(product.getStore() != null ? product.getStore().getSlug() : null)
                .primaryImageUrl(primaryImg)
                .isFeatured(product.getIsFeatured())
                .status(product.getStatus().name())
                .variants(variantDTOs)
                .images(imageDTOs)
                .availableSizes(List.copyOf(sizes))
                .availableColors(List.copyOf(colors))
                .colorImages(colorImages)
                .galleryThumbnails(galleryThumbnails)
                .totalStock(totalStock)
                .variantCount(sourceVariants.size())
                .inStock(totalStock > 0)
                .minPrice(minPrice)
                .maxPrice(maxPrice)
                .discountPercent(discountPercent)
                .build();
    }

    private int sizeSortOrder(String size) {
        if (size == null || size.isBlank()) return 999;
        String s = size.trim().toUpperCase(Locale.ROOT);
        return switch (s) {
            case "XXS" -> 1;
            case "XS" -> 2;
            case "S" -> 3;
            case "M" -> 4;
            case "L" -> 5;
            case "XL" -> 6;
            case "XXL", "2XL" -> 7;
            case "3XL" -> 8;
            case "FREESIZE", "ONE SIZE" -> 500;
            default -> {
                try {
                    yield 100 + Integer.parseInt(s);
                } catch (NumberFormatException ignored) {
                    yield 600;
                }
            }
        };
    }

    private String normalizeImageKey(String url) {
        int q = url.indexOf('?');
        return (q > 0 ? url.substring(0, q) : url).trim().toLowerCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
