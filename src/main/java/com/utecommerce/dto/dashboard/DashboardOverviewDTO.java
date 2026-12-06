package com.utecommerce.dto.dashboard;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardOverviewDTO {
    private BigDecimal grossRevenue;
    private BigDecimal refundedAmount;
    private BigDecimal netRevenue;
    private BigDecimal totalCommissionRevenue;
    private long totalOrders;
    private long pendingOrders;
    private long deliveredOrders;
    private long totalProducts;
    private long totalUsers;
    private long totalStores;
    private long pendingStores;
    private long activeShippers;
    private long totalCarriers;
    private long pendingReturns;
    private long totalVisibleReviews;
    private double averageRating;
    private String revenueDefinition;
}
