package com.utecommerce.dto.review;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReviewOrderOption {
    private Long orderId;
    private String orderCode;
    private Long productId;
    private String productName;
    private String productSlug;
    private String productColor;
    private String productSize;
    private LocalDateTime orderDate;
}
