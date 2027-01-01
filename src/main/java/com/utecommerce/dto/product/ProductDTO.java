package com.utecommerce.dto.product;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductDTO {
    private Long id;
    private String name;
    private String slug;
    private String shortDescription;
    private String description;
    private BigDecimal basePrice;
    private BigDecimal originalPrice;
    private String categoryName;
    private Long categoryId;
    private Long brandId;
    private String brandName;
    private Long storeId;
    private String storeName;
    private String storeSlug;
    private String primaryImageUrl;
    private Boolean isFeatured;
    private String status;

    @Builder.Default
    private List<ProductVariantDTO> variants = new ArrayList<>();

    @Builder.Default
    private List<ProductImageDTO> images = new ArrayList<>();

    @Builder.Default
    private List<String> availableSizes = new ArrayList<>();

    @Builder.Default
    private List<String> availableColors = new ArrayList<>();

    @Builder.Default
    private Map<String, String> colorImages = new LinkedHashMap<>();

    @Builder.Default
    private List<GalleryThumb> galleryThumbnails = new ArrayList<>();

    private Integer totalStock;
    private Integer variantCount;
    private Boolean inStock;
    private BigDecimal minPrice;
    private BigDecimal maxPrice;
    private Integer discountPercent;

    public record GalleryThumb(String imageUrl, String altText, String colorLabel) {}
}
