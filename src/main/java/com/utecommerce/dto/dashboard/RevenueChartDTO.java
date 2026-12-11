package com.utecommerce.dto.dashboard;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RevenueChartDTO {
    private List<String> labels;
    private List<BigDecimal> values;
    private BigDecimal total;
    private BigDecimal averagePerDay;
    private String period;
}
