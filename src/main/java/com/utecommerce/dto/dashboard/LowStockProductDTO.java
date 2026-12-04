package com.utecommerce.dto.dashboard;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LowStockProductDTO {
    private Long variantId;
    private Long productId;
    private String productName;
    private String sku;
    private String size;
    private String color;
    private String imageUrl;
    private int stockQuantity;
    private String categoryName;
    private String brandName;
}
