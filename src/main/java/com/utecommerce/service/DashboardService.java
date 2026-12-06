package com.utecommerce.service;

import com.utecommerce.dto.dashboard.DashboardOverviewDTO;
import com.utecommerce.dto.dashboard.DashboardPeriod;
import com.utecommerce.dto.dashboard.LowStockProductDTO;
import com.utecommerce.dto.dashboard.OrderStatusChartDTO;
import com.utecommerce.dto.dashboard.RecentOrderDTO;
import com.utecommerce.dto.dashboard.RegistrationPeriod;
import com.utecommerce.dto.dashboard.RevenueChartDTO;
import com.utecommerce.dto.dashboard.StoreRevenueDTO;
import com.utecommerce.dto.dashboard.TopProductDTO;
import com.utecommerce.dto.dashboard.UserRegistrationChartDTO;

import java.util.List;

public interface DashboardService {

    DashboardOverviewDTO getOverview();

    RevenueChartDTO getRevenueChart(DashboardPeriod period);

    OrderStatusChartDTO getOrderStatusChart();

    UserRegistrationChartDTO getUserRegistrationChart(RegistrationPeriod period);

    List<TopProductDTO> getTopProducts(int limit);

    List<StoreRevenueDTO> getTopStores(int limit);

    List<RecentOrderDTO> getRecentOrders(int limit);

    List<LowStockProductDTO> getLowStockProducts(int threshold);
}
