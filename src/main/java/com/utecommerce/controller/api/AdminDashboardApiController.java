package com.utecommerce.controller.api;

import com.utecommerce.dto.common.ApiResponse;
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
import com.utecommerce.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/dashboard")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminDashboardApiController {

    private final DashboardService dashboardService;

    @GetMapping("/overview")
    public ResponseEntity<ApiResponse<DashboardOverviewDTO>> getOverview() {
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy thống kê tổng quan thành công",
                dashboardService.getOverview()));
    }

    @GetMapping("/revenue-chart")
    public ResponseEntity<ApiResponse<RevenueChartDTO>> getRevenueChart(
            @RequestParam(defaultValue = "THIRTY_DAYS") DashboardPeriod period) {
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy biểu đồ doanh thu thành công",
                dashboardService.getRevenueChart(period)));
    }

    @GetMapping("/order-status-chart")
    public ResponseEntity<ApiResponse<OrderStatusChartDTO>> getOrderStatusChart() {
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy biểu đồ trạng thái đơn hàng thành công",
                dashboardService.getOrderStatusChart()));
    }

    @GetMapping("/user-registration-chart")
    public ResponseEntity<ApiResponse<UserRegistrationChartDTO>> getUserRegistrationChart(
            @RequestParam(defaultValue = "MONTHLY") RegistrationPeriod period) {
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy biểu đồ khách hàng mới thành công",
                dashboardService.getUserRegistrationChart(period)));
    }

    @GetMapping("/top-products")
    public ResponseEntity<ApiResponse<List<TopProductDTO>>> getTopProducts(
            @RequestParam(defaultValue = "5") int limit) {
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy top sản phẩm bán chạy thành công",
                dashboardService.getTopProducts(limit)));
    }

    @GetMapping("/top-stores")
    public ResponseEntity<ApiResponse<List<StoreRevenueDTO>>> getTopStores(
            @RequestParam(defaultValue = "5") int limit) {
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy doanh thu các cửa hàng thành công",
                dashboardService.getTopStores(limit)));
    }

    @GetMapping("/recent-orders")
    public ResponseEntity<ApiResponse<List<RecentOrderDTO>>> getRecentOrders(
            @RequestParam(defaultValue = "10") int limit) {
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy danh sách đơn hàng gần đây thành công",
                dashboardService.getRecentOrders(limit)));
    }

    @GetMapping("/low-stock-products")
    public ResponseEntity<ApiResponse<List<LowStockProductDTO>>> getLowStockProducts(
            @RequestParam(defaultValue = "10") int threshold) {
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy danh sách biến thể sắp hết hàng thành công",
                dashboardService.getLowStockProducts(threshold)));
    }
}
