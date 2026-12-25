package com.utecommerce.service.impl;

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
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.entity.ReturnRequest;
import com.utecommerce.entity.ReturnStatus;
import com.utecommerce.entity.ReviewStatus;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.StoreStatus;
import com.utecommerce.entity.User;
import com.utecommerce.repository.DashboardQueryRepository;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.ReturnRequestRepository;
import com.utecommerce.repository.ReviewRepository;
import com.utecommerce.repository.ShippingCarrierRepository;
import com.utecommerce.repository.StoreRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.DashboardService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(readOnly = true)
public class DashboardServiceImpl implements DashboardService {

    private static final DateTimeFormatter LABEL_FORMATTER = DateTimeFormatter.ofPattern("dd/MM");
    private static final String REVENUE_DEFINITION =
            "GMV thuần toàn sàn = Tổng đơn Đã giao (DELIVERED) - Tổng hoàn trả Đã duyệt (APPROVED)";

    private final DashboardQueryRepository dashboardQueryRepository;
    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final StoreRepository storeRepository;
    private final ShippingCarrierRepository carrierRepository;
    private final ReturnRequestRepository returnRequestRepository;
    private final ReviewRepository reviewRepository;
    private final Clock clock;

    @Override
    public DashboardOverviewDTO getOverview() {
        // Đơn trả hàng chuyển sang RETURNED: vẫn tính vào doanh thu gộp, tiền hoàn được trừ riêng bên dưới
        BigDecimal grossRevenue = dashboardQueryRepository.sumRevenueByOrderStatus(OrderStatus.DELIVERED)
                .add(dashboardQueryRepository.sumRevenueByOrderStatus(OrderStatus.RETURNED));
        BigDecimal refunded = returnRequestRepository.sumApprovedRefundAmount();
        if (refunded == null) {
            refunded = BigDecimal.ZERO;
        }
        BigDecimal netRevenue = grossRevenue.subtract(refunded);
        if (netRevenue.compareTo(BigDecimal.ZERO) < 0) {
            netRevenue = BigDecimal.ZERO;
        }

        BigDecimal commissionRevenue = dashboardQueryRepository.sumCommissionByOrderStatus(OrderStatus.DELIVERED);
        long totalOrders = orderRepository.count();
        long pendingOrders = orderRepository.countByStatus(OrderStatus.PENDING_CONFIRMATION);
        long deliveredOrders = orderRepository.countByStatus(OrderStatus.DELIVERED);
        long totalProducts = productRepository.count();
        long totalUsers = userRepository.count();
        long totalStores = storeRepository.count();
        long pendingStores = storeRepository.countByStatus(StoreStatus.PENDING);
        long activeShippers = userRepository.countByRoleAndActiveTrue(Role.ROLE_SHIPPER);
        long totalCarriers = carrierRepository.countByActiveTrue();
        long pendingReturns = returnRequestRepository.countByStatus(ReturnStatus.PENDING);
        long totalVisibleReviews = reviewRepository.countByStatus(ReviewStatus.VISIBLE);
        Double avgRaw = reviewRepository.calculateOverallVisibleAverageRating();
        double averageRating = avgRaw == null ? 0.0 : Math.round(avgRaw * 10.0) / 10.0;

        return DashboardOverviewDTO.builder()
                .grossRevenue(grossRevenue)
                .refundedAmount(refunded)
                .netRevenue(netRevenue)
                .totalCommissionRevenue(commissionRevenue)
                .totalOrders(totalOrders)
                .pendingOrders(pendingOrders)
                .deliveredOrders(deliveredOrders)
                .totalProducts(totalProducts)
                .totalUsers(totalUsers)
                .totalStores(totalStores)
                .pendingStores(pendingStores)
                .activeShippers(activeShippers)
                .totalCarriers(totalCarriers)
                .pendingReturns(pendingReturns)
                .totalVisibleReviews(totalVisibleReviews)
                .averageRating(averageRating)
                .revenueDefinition(REVENUE_DEFINITION)
                .build();
    }

    @Override
    public RevenueChartDTO getRevenueChart(DashboardPeriod period) {
        DashboardPeriod safePeriod = period == null ? DashboardPeriod.THIRTY_DAYS : period;
        LocalDate endDate = LocalDate.now(clock);
        LocalDate startDate = endDate.minusDays(safePeriod.getDays() - 1L);
        LocalDateTime startDateTime = startDate.atStartOfDay();
        LocalDateTime endDateTime = endDate.atTime(LocalTime.MAX);

        List<Order> deliveredOrders = new ArrayList<>(dashboardQueryRepository.findOrdersByStatusBetween(
                OrderStatus.DELIVERED, startDateTime, endDateTime));
        deliveredOrders.addAll(dashboardQueryRepository.findOrdersByStatusBetween(
                OrderStatus.RETURNED, startDateTime, endDateTime));
        Map<LocalDate, BigDecimal> revenueByDate = deliveredOrders.stream()
                .filter(o -> o.getCreatedAt() != null && o.getTotalAmount() != null)
                .collect(Collectors.groupingBy(
                        o -> o.getCreatedAt().toLocalDate(),
                        Collectors.reducing(BigDecimal.ZERO, Order::getTotalAmount, BigDecimal::add)
                ));

        List<ReturnRequest> approvedReturns = returnRequestRepository.findByStatusAndResolvedAtBetween(
                ReturnStatus.APPROVED, startDateTime, endDateTime);
        Map<LocalDate, BigDecimal> refundByDate = approvedReturns.stream()
                .filter(r -> r.getResolvedAt() != null && r.getRefundAmount() != null)
                .collect(Collectors.groupingBy(
                        r -> r.getResolvedAt().toLocalDate(),
                        Collectors.reducing(BigDecimal.ZERO, ReturnRequest::getRefundAmount, BigDecimal::add)
                ));

        List<String> labels = new ArrayList<>();
        List<BigDecimal> values = new ArrayList<>();
        LocalDate cursor = startDate;
        while (!cursor.isAfter(endDate)) {
            labels.add(cursor.format(LABEL_FORMATTER));
            BigDecimal dayNet = revenueByDate.getOrDefault(cursor, BigDecimal.ZERO)
                    .subtract(refundByDate.getOrDefault(cursor, BigDecimal.ZERO));
            if (dayNet.compareTo(BigDecimal.ZERO) < 0) {
                dayNet = BigDecimal.ZERO;
            }
            values.add(dayNet);
            cursor = cursor.plusDays(1);
        }

        BigDecimal total = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal averagePerDay = total.divide(
                BigDecimal.valueOf(safePeriod.getDays()),
                2,
                RoundingMode.HALF_UP
        );

        return RevenueChartDTO.builder()
                .labels(labels)
                .values(values)
                .total(total)
                .averagePerDay(averagePerDay)
                .period(safePeriod.name())
                .build();
    }

    @Override
    public OrderStatusChartDTO getOrderStatusChart() {
        List<Object[]> rows = dashboardQueryRepository.countOrdersGroupedByStatus();
        Map<OrderStatus, Long> counts = new EnumMap<>(OrderStatus.class);
        for (Object[] row : rows) {
            OrderStatus status = (OrderStatus) row[0];
            Long count = ((Number) row[1]).longValue();
            counts.put(status, count);
        }

        long totalOrders = counts.values().stream().mapToLong(Long::longValue).sum();
        List<String> labels = new ArrayList<>();
        List<Long> values = new ArrayList<>();
        List<Double> percentages = new ArrayList<>();

        for (OrderStatus status : OrderStatus.values()) {
            long count = counts.getOrDefault(status, 0L);
            double pct = totalOrders > 0 ? Math.round((count * 100.0 / totalOrders) * 100.0) / 100.0 : 0.0;
            labels.add(toStatusLabel(status));
            values.add(count);
            percentages.add(pct);
        }

        return OrderStatusChartDTO.builder()
                .labels(labels)
                .values(values)
                .percentages(percentages)
                .totalOrders(totalOrders)
                .build();
    }

    @Override
    public UserRegistrationChartDTO getUserRegistrationChart(RegistrationPeriod period) {
        RegistrationPeriod safePeriod = period == null ? RegistrationPeriod.MONTHLY : period;
        LocalDate endDate = LocalDate.now(clock);
        LocalDate startDate = endDate.minusDays(safePeriod.getDays() - 1L);
        LocalDateTime startDateTime = startDate.atStartOfDay();
        LocalDateTime endDateTime = endDate.atTime(LocalTime.MAX);

        List<User> users = dashboardQueryRepository.findUsersCreatedBetween(startDateTime, endDateTime);
        Map<LocalDate, Long> countByDate = users.stream()
                .filter(u -> u.getCreatedAt() != null)
                .collect(Collectors.groupingBy(
                        u -> u.getCreatedAt().toLocalDate(),
                        Collectors.counting()
                ));

        List<String> labels = new ArrayList<>();
        List<Long> values = new ArrayList<>();
        LocalDate cursor = startDate;
        while (!cursor.isAfter(endDate)) {
            labels.add(cursor.format(LABEL_FORMATTER));
            values.add(countByDate.getOrDefault(cursor, 0L));
            cursor = cursor.plusDays(1);
        }

        long total = values.stream().mapToLong(Long::longValue).sum();
        return UserRegistrationChartDTO.builder()
                .labels(labels)
                .values(values)
                .total(total)
                .period(safePeriod.name())
                .build();
    }

    @Override
    public List<TopProductDTO> getTopProducts(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 50));
        List<Object[]> rows = dashboardQueryRepository.findTopSellingProducts(OrderStatus.DELIVERED, safeLimit);
        Set<Long> productIds = rows.stream()
                .map(row -> ((Number) row[0]).longValue())
                .collect(Collectors.toSet());
        Map<Long, String> imageMap = dashboardQueryRepository.findPrimaryImageUrlsByProductIds(productIds);

        return rows.stream()
                .map(row -> {
                    Long productId = ((Number) row[0]).longValue();
                    return TopProductDTO.builder()
                            .productId(productId)
                            .productName((String) row[1])
                            .imageUrl(imageMap.get(productId))
                            .totalSold(((Number) row[2]).longValue())
                            .revenue(row[3] != null ? (BigDecimal) row[3] : BigDecimal.ZERO)
                            .build();
                })
                .toList();
    }

    @Override
    public List<StoreRevenueDTO> getTopStores(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 50));
        List<Object[]> rows = dashboardQueryRepository.findTopStoresByRevenue(OrderStatus.DELIVERED, safeLimit);
        return rows.stream()
                .map(row -> StoreRevenueDTO.builder()
                        .storeId(((Number) row[0]).longValue())
                        .storeName((String) row[1])
                        .ownerName((String) row[2])
                        .commissionRatePercent(row[3] instanceof BigDecimal bd ? bd : new BigDecimal(row[3].toString()))
                        .deliveredOrderCount(((Number) row[4]).longValue())
                        .grossRevenue(row[5] != null ? (BigDecimal) row[5] : BigDecimal.ZERO)
                        .platformCommission(row[6] != null ? (BigDecimal) row[6] : BigDecimal.ZERO)
                        .storeNetRevenue(row[7] != null ? (BigDecimal) row[7] : BigDecimal.ZERO)
                        .build())
                .toList();
    }

    @Override
    public List<RecentOrderDTO> getRecentOrders(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        List<Order> orders = dashboardQueryRepository.findRecentOrders(safeLimit);

        return orders.stream()
                .map(order -> RecentOrderDTO.builder()
                        .orderId(order.getId())
                        .orderCode(order.getOrderCode())
                        .customerName(order.getRecipientName())
                        .customerEmail(order.getUser() != null ? order.getUser().getEmail() : "")
                        .totalAmount(order.getTotalAmount())
                        .status(order.getStatus())
                        .statusLabel(toStatusLabel(order.getStatus()))
                        .badgeClass(toStatusBadgeClass(order.getStatus()))
                        .createdAt(order.getCreatedAt())
                        .build())
                .toList();
    }

    @Override
    public List<LowStockProductDTO> getLowStockProducts(int threshold) {
        int safeThreshold = Math.max(0, threshold);
        List<ProductVariant> variants = dashboardQueryRepository.findLowStockVariants(safeThreshold);
        Set<Long> productIds = variants.stream()
                .map(v -> v.getProduct().getId())
                .collect(Collectors.toSet());
        Map<Long, String> imageMap = dashboardQueryRepository.findPrimaryImageUrlsByProductIds(productIds);

        return variants.stream()
                .map(v -> LowStockProductDTO.builder()
                        .variantId(v.getId())
                        .productId(v.getProduct().getId())
                        .productName(v.getProduct().getName())
                        .sku(v.getSku())
                        .size(v.getSize())
                        .color(v.getColor())
                        .imageUrl(imageMap.get(v.getProduct().getId()))
                        .stockQuantity(v.getStockQuantity() != null ? v.getStockQuantity() : 0)
                        .categoryName(v.getProduct().getCategory() != null ? v.getProduct().getCategory().getName() : "N/A")
                        .brandName(v.getProduct().getBrand() != null ? v.getProduct().getBrand().getName() : "N/A")
                        .build())
                .toList();
    }

    private String toStatusLabel(OrderStatus status) {
        return switch (status) {
            case PENDING_CONFIRMATION -> "Chờ xác nhận";
            case CONFIRMED -> "Đã xác nhận";
            case PROCESSING -> "Đang đóng gói";
            case READY_FOR_PICKUP -> "Chờ lấy hàng";
            case PICKED_UP -> "Đã lấy hàng";
            case SHIPPED -> "Đang giao hàng";
            case DELIVERED -> "Đã giao hàng";
            case CANCELLED -> "Đã hủy";
            case RETURN_REQUESTED -> "Yêu cầu đổi trả";
            case RETURNED -> "Đã trả hàng";
        };
    }

    private String toStatusBadgeClass(OrderStatus status) {
        return switch (status) {
            case PENDING_CONFIRMATION -> "bg-warning-subtle text-warning-emphasis";
            case CONFIRMED -> "bg-info-subtle text-info-emphasis";
            case PROCESSING, READY_FOR_PICKUP -> "bg-primary-subtle text-primary";
            case PICKED_UP, SHIPPED -> "bg-secondary-subtle text-secondary";
            case DELIVERED -> "bg-success-subtle text-success";
            case CANCELLED, RETURNED -> "bg-danger-subtle text-danger";
            case RETURN_REQUESTED -> "bg-warning text-dark";
        };
    }
}
