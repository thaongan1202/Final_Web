package com.utecommerce.dto.cart;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CartItemDTO {
    private Long id;
    private Long variantId;
    private Long storeId;
    private String storeName;
    private String productName;
    private String productSlug;
    private String imageUrl;
    private String sku;
    private String size;
    private String color;
    private BigDecimal unitPrice;
    private Integer quantity;
    private Integer availableQuantity;
    private BigDecimal subtotal;
    /** Lý do không thể đặt mua (hết hàng, ngừng bán...); null nếu hợp lệ. */
    private String problem;
}
