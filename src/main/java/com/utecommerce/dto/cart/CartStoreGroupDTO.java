package com.utecommerce.dto.cart;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Nhóm sản phẩm trong giỏ theo từng Shop. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CartStoreGroupDTO {
    /** Null với sản phẩm chưa gắn Shop (do sàn bán trực tiếp). */
    private Long storeId;
    private String storeName;
    @Builder.Default
    private List<CartItemDTO> items = new ArrayList<>();
    private BigDecimal subtotal;
}
