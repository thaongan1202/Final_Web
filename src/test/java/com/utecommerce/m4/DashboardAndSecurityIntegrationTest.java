package com.utecommerce.m4;

import com.utecommerce.dto.dashboard.DashboardOverviewDTO;
import com.utecommerce.dto.dashboard.DashboardPeriod;
import com.utecommerce.dto.dashboard.LowStockProductDTO;
import com.utecommerce.dto.dashboard.OrderStatusChartDTO;
import com.utecommerce.dto.dashboard.RevenueChartDTO;
import com.utecommerce.dto.dashboard.TopProductDTO;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderItem;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.entity.ReturnRequest;
import com.utecommerce.entity.ReturnStatus;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.User;
import com.utecommerce.repository.NotificationRepository;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.ProductVariantRepository;
import com.utecommerce.repository.ReturnRequestRepository;
import com.utecommerce.repository.ReviewRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.DashboardService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class DashboardAndSecurityIntegrationTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private DashboardService dashboardService;
    @Autowired
    private OrderRepository orderRepository;
    @Autowired
    private ReturnRequestRepository returnRequestRepository;
    @Autowired
    private ReviewRepository reviewRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductVariantRepository variantRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private Clock clock;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private User customer;
    private Product product;
    private ProductVariant lowStockVariant;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        reviewRepository.deleteAll();
        returnRequestRepository.deleteAll();
        notificationRepository.deleteAll();
        orderRepository.deleteAll();

        customer = userRepository.findByEmail("user@utecommerce.com").orElseGet(() -> userRepository.save(User.builder()
                .email("user@utecommerce.com")
                .password("encoded")
                .fullName("Sinh Viên UTE")
                .role(Role.ROLE_USER)
                .active(true)
                .build()));

        userRepository.findByEmail("admin@utecommerce.com").orElseGet(() -> userRepository.save(User.builder()
                .email("admin@utecommerce.com")
                .password("encoded")
                .fullName("Admin UTE")
                .role(Role.ROLE_ADMIN)
                .active(true)
                .build()));

        String uid = UUID.randomUUID().toString().substring(0, 8);
        product = productRepository.save(Product.builder()
                .name("Áo Khoác UTE " + uid)
                .slug("ao-khoac-ute-" + uid)
                .basePrice(new BigDecimal("400000"))
                .status(Product.ProductStatus.ACTIVE)
                .build());
        lowStockVariant = variantRepository.save(ProductVariant.builder()
                .product(product)
                .sku("JACKET-LOW-" + uid)
                .size("M")
                .color("Đen")
                .price(new BigDecimal("400000"))
                .stockQuantity(3)
                .active(true)
                .build());
    }

    @Test
    @DisplayName("M4-T11: Dashboard aggregates revenue, date boundaries, refunds, status chart, top products & low stock")
    void dashboardAggregationsAndDateBoundaries() {
        LocalDate today = LocalDate.now(clock);

        // 1. Delivered order today (800,000đ, qty 2)
        Order deliveredToday = createOrder(customer, OrderStatus.DELIVERED, 2, new BigDecimal("400000"));
        setOrderCreatedAt(deliveredToday.getId(), today.atTime(12, 0));

        // 2. Delivered order 20 days ago (outside 7-day window, 400,000đ, qty 1)
        Order deliveredOld = createOrder(customer, OrderStatus.DELIVERED, 1, new BigDecimal("400000"));
        setOrderCreatedAt(deliveredOld.getId(), today.minusDays(20).atTime(10, 0));

        // 3. Pending order today (should NOT count toward DELIVERED revenue)
        createOrder(customer, OrderStatus.PENDING_CONFIRMATION, 1, new BigDecimal("400000"));

        // 4. Approved return on old order refunded today (200,000đ)
        returnRequestRepository.saveAndFlush(ReturnRequest.builder()
                .order(deliveredOld)
                .user(customer)
                .reason("Lỗi đường may cần hoàn trả một phần kiểm thử")
                .status(ReturnStatus.APPROVED)
                .refundAmount(new BigDecimal("200000"))
                .resolvedAt(today.atTime(15, 0))
                .build());

        DashboardOverviewDTO overview = dashboardService.getOverview();
        assertThat(overview.getGrossRevenue()).isEqualByComparingTo("1200000");
        assertThat(overview.getRefundedAmount()).isEqualByComparingTo("200000");
        assertThat(overview.getNetRevenue()).isEqualByComparingTo("1000000");
        assertThat(overview.getTotalOrders()).isEqualTo(3);
        assertThat(overview.getPendingOrders()).isEqualTo(1);
        assertThat(overview.getDeliveredOrders()).isEqualTo(2);

        // 7-day chart includes today's 800,000 - today's 200,000 refund = 600,000; excludes 20-day-old 400,000
        RevenueChartDTO chart7 = dashboardService.getRevenueChart(DashboardPeriod.SEVEN_DAYS);
        assertThat(chart7.getLabels()).hasSize(7);
        assertThat(chart7.getValues()).hasSize(7);
        assertThat(chart7.getTotal()).isEqualByComparingTo("600000");

        OrderStatusChartDTO statusChart = dashboardService.getOrderStatusChart();
        assertThat(statusChart.getTotalOrders()).isEqualTo(3);
        assertThat(statusChart.getLabels()).hasSize(OrderStatus.values().length);

        List<TopProductDTO> topProducts = dashboardService.getTopProducts(5);
        assertThat(topProducts).isNotEmpty();
        assertThat(topProducts.get(0).getProductId()).isEqualTo(product.getId());
        assertThat(topProducts.get(0).getTotalSold()).isEqualTo(3L);

        List<LowStockProductDTO> lowStock = dashboardService.getLowStockProducts(5);
        assertThat(lowStock).anyMatch(item -> item.getSku().equals(lowStockVariant.getSku()) && item.getStockQuantity() == 3);
    }

    @Test
    @DisplayName("M4-T12: Customer (ROLE_USER) is denied access (403) to all Admin M4 routes and APIs")
    @WithMockUser(username = "user@utecommerce.com", roles = "USER")
    void customerCannotAccessAdminDashboardAndOperations() throws Exception {
        mockMvc.perform(get("/admin/dashboard")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/reviews")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/returns")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/notifications")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/dashboard/overview")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/dashboard/revenue-chart")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/notifications")).andExpect(status().isForbidden());

        // Customer CAN access own account M4 pages and public product detail with reviews fragment
        mockMvc.perform(get("/account/reviews")).andExpect(status().isOk());
        mockMvc.perform(get("/account/returns")).andExpect(status().isOk());
        mockMvc.perform(get("/account/notifications")).andExpect(status().isOk());
        mockMvc.perform(get("/products/" + product.getSlug())).andExpect(status().isOk());

        // CSRF protection rejects POST without token
        mockMvc.perform(post("/account/notifications/read-all")).andExpect(status().isForbidden());
        mockMvc.perform(post("/account/notifications/read-all").with(csrf())).andExpect(status().is3xxRedirection());
    }

    @Test
    @DisplayName("Admin (ROLE_ADMIN) renders all M4 Admin views and analytics APIs cleanly")
    @WithMockUser(username = "admin@utecommerce.com", roles = "ADMIN")
    void adminCanAccessAllM4PagesAndApis() throws Exception {
        mockMvc.perform(get("/admin/dashboard")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/reviews")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/returns")).andExpect(status().isOk());
        mockMvc.perform(get("/admin/notifications")).andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/admin/dashboard/overview")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/dashboard/revenue-chart?period=SEVEN_DAYS")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/dashboard/order-status-chart")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/dashboard/user-registration-chart?period=WEEKLY")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/dashboard/top-products")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/dashboard/recent-orders")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/dashboard/low-stock-products")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/notifications/unread-count")).andExpect(status().isOk());
    }

    private Order createOrder(User user, OrderStatus status, int qty, BigDecimal unitPrice) {
        BigDecimal total = unitPrice.multiply(BigDecimal.valueOf(qty));
        Order order = Order.builder()
                .orderCode("DASH-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .user(user)
                .status(status)
                .subtotal(total)
                .totalAmount(total)
                .recipientName(user.getFullName())
                .recipientPhone("0900000009")
                .shippingAddress("01 Võ Văn Ngân")
                .build();
        order.getItems().add(OrderItem.builder()
                .order(order)
                .variant(lowStockVariant)
                .skuSnapshot(lowStockVariant.getSku())
                .productNameSnapshot(product.getName())
                .sizeSnapshot(lowStockVariant.getSize())
                .colorSnapshot(lowStockVariant.getColor())
                .quantity(qty)
                .unitPrice(unitPrice)
                .lineTotal(total)
                .build());
        return orderRepository.saveAndFlush(order);
    }

    private void setOrderCreatedAt(Long orderId, LocalDateTime time) {
        jdbcTemplate.update(
                "UPDATE orders SET created_at = ?, updated_at = ? WHERE id = ?",
                Timestamp.valueOf(time), Timestamp.valueOf(time), orderId);
    }
}
