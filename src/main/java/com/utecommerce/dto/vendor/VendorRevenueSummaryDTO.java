package com.utecommerce.dto.vendor;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VendorRevenueSummaryDTO {
    private long totalOrders;
    private long pendingOrders;
    private long confirmedOrders;
    private long shippingOrders;
    private long deliveredOrders;
    private long cancelledOrders;
    private long returnedOrders;
    private BigDecimal grossRevenue;
    private BigDecimal appCommissionDeducted;
    private BigDecimal netRevenue;
    private BigDecimal walletBalance;
    private BigDecimal commissionRatePercent;
    private long followerCount;
    private long productCount;
}
