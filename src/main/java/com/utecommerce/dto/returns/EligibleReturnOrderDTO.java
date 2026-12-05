package com.utecommerce.dto.returns;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EligibleReturnOrderDTO {
    private Long orderId;
    private String orderCode;
    private BigDecimal totalAmount;
    private LocalDateTime orderDate;
    private LocalDateTime returnDeadline;
}
