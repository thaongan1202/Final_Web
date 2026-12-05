package com.utecommerce.dto.dashboard;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderStatusChartDTO {
    private List<String> labels;
    private List<Long> values;
    private List<Double> percentages;
    private long totalOrders;
}
