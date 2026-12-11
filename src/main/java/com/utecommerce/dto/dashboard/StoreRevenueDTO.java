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
public class StoreRevenueDTO {
    private Long storeId;
    private String storeName;
    private String ownerName;
    private BigDecimal commissionRatePercent;
    private long deliveredOrderCount;
    private BigDecimal grossRevenue;
    private BigDecimal platformCommission;
    private BigDecimal storeNetRevenue;
}
