package com.utecommerce.dto.product;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Hợp đồng tích hợp (Shared Integration Contract) giữa M2 (Catalog/Inventory) và M3 (Cart/Checkout/Order).
 * M3 dùng DTO này để kiểm tra giá hiện hành, trạng thái kinh doanh và tồn kho khả dụng phía server,
 * không tin giá hoặc trạng thái do trình duyệt gửi lên.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VariantSnapshotDTO {
    private Long variantId;
    private Long productId;
    private String sku;
    private String productName;
    private String productSlug;
    private String size;
    private String color;
    private BigDecimal unitPrice;
    private boolean active;
    private boolean productActive;
    private int availableQuantity;
    private String primaryImageUrl;
    private Long version;

    public boolean isSellable() {
        return active && productActive && availableQuantity > 0;
    }

    public boolean isAvailableForQuantity(int requestedQuantity) {
        return requestedQuantity > 0 && active && productActive && availableQuantity >= requestedQuantity;
    }
}
