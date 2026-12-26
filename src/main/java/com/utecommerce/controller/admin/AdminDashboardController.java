package com.utecommerce.controller.admin;

import com.utecommerce.dto.dashboard.DashboardOverviewDTO;
import com.utecommerce.dto.dashboard.DashboardPeriod;
import com.utecommerce.dto.dashboard.RegistrationPeriod;
import com.utecommerce.service.DashboardService;
import com.utecommerce.service.NotificationService;
import com.utecommerce.service.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequestMapping("/admin")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminDashboardController {

    private final DashboardService dashboardService;
    private final NotificationService notificationService;
    private final ReviewService reviewService;

    @GetMapping({"", "/dashboard"})
    public String dashboard(
            @RequestParam(defaultValue = "THIRTY_DAYS") DashboardPeriod revenuePeriod,
            @RequestParam(defaultValue = "MONTHLY") RegistrationPeriod registrationPeriod,
            @RequestParam(defaultValue = "10") int lowStockThreshold,
            Model model) {
        DashboardOverviewDTO overview = dashboardService.getOverview();

        model.addAttribute("overview", overview);
        model.addAttribute("totalProducts", overview.getTotalProducts());
        model.addAttribute("totalOrders", overview.getTotalOrders());
        model.addAttribute("totalUsers", overview.getTotalUsers());
        model.addAttribute("pendingOrders", overview.getPendingOrders());

        model.addAttribute("revenuePeriod", revenuePeriod);
        model.addAttribute("registrationPeriod", registrationPeriod);
        model.addAttribute("lowStockThreshold", lowStockThreshold);
        model.addAttribute("dashboardPeriods", DashboardPeriod.values());
        model.addAttribute("registrationPeriods", RegistrationPeriod.values());

        model.addAttribute("topProducts", dashboardService.getTopProducts(5));
        model.addAttribute("topStores", dashboardService.getTopStores(5));
        model.addAttribute("recentOrders", dashboardService.getRecentOrders(10));
        model.addAttribute("lowStockProducts", dashboardService.getLowStockProducts(lowStockThreshold));
        model.addAttribute("unreadAdminNotifications", notificationService.countUnreadAdminNotifications());
        model.addAttribute("sentimentSummary", reviewService.getSentimentSummary());
        model.addAttribute("pageTitle", "Bảng điều khiển Quản trị - UTECommerce");
        return "admin/dashboard";
    }
}
