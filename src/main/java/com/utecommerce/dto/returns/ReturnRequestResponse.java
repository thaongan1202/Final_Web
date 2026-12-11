package com.utecommerce.dto.returns;

import com.utecommerce.entity.ReturnStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReturnRequestResponse {
    private Long id;
    private Long orderId;
    private String orderCode;
    private String customerName;
    private String customerEmail;
    private String reason;
    private ReturnStatus status;
    private String statusLabel;
    private String decisionNote;
    private BigDecimal refundAmount;
    private BigDecimal orderAmount;
    private LocalDateTime orderCreatedAt;
    private LocalDateTime createdAt;
    private LocalDateTime resolvedAt;
    private String resolvedByName;
    private List<ReturnEvidenceResponse> evidences;
}
