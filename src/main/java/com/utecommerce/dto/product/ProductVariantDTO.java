package com.utecommerce.dto.product;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductVariantDTO {
    private Long id;
    private Long productId;
    private String productName;
    private String productSlug;
    private String sku;
    private String size;
    private String color;
    private String imageUrl;
    private BigDecimal price;
    private Integer stockQuantity;
    private Boolean active;
    private Long version;

    public boolean isInStock() {
        return Boolean.TRUE.equals(active) && stockQuantity != null && stockQuantity > 0;
    }
}
