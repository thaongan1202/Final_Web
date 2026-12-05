package com.utecommerce.config;

import com.utecommerce.entity.Notification;
import com.utecommerce.entity.NotificationAudience;
import com.utecommerce.entity.NotificationType;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderItem;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.entity.User;
import com.utecommerce.repository.NotificationRepository;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.ProductVariantRepository;
import com.utecommerce.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Seeds sample orders and notifications on an empty local database after DataInitializer finishes,
 * so M4 features (Dashboard charts, Review eligibility, Return requests, Notification inbox) can be
 * demonstrated immediately without waiting for M3 checkout. Disabled in 'test' profile.
 */
@Component
@Profile("!test")
@RequiredArgsConstructor
@Slf4j
public class M4DemoDataInitializer {

    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final OrderRepository orderRepository;
    private final NotificationRepository notificationRepository;

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seedDemoData() {
        try {
            if (orderRepository.count() > 0) {
                return;
            }

            User customer = userRepository.findByEmail("user@utecommerce.com").orElse(null);
            List<Product> products = productRepository.findAll();
            if (customer == null || products.isEmpty()) {
                return;
            }

            Product firstProduct = products.get(0);
            List<ProductVariant> variants = variantRepository.findByProductIdAndActiveTrue(firstProduct.getId());
            if (variants.isEmpty()) {
                return;
            }
            ProductVariant variant = variants.get(0);

            // Add a low-stock variant so the dashboard low-stock widget has demo data
            if (!variantRepository.existsBySku("TSHIRT-UTE-WHT-M")) {
                variantRepository.save(ProductVariant.builder()
                        .product(firstProduct)
                        .sku("TSHIRT-UTE-WHT-M")
                        .size("M")
                        .color("Trắng")
                        .price(variant.getPrice())
                        .stockQuantity(4)
                        .active(true)
                        .build());
            }

            // Order 1: DELIVERED (eligible for customer review & return request demo!)
            Order deliveredOrder = buildSampleOrder(
                    "UTE-2026-0001", customer, variant, 2, OrderStatus.DELIVERED, "PAID");
            // Order 2: DELIVERED (second delivered order for dashboard & review/return demo)
            Order deliveredOrder2 = buildSampleOrder(
                    "UTE-2026-0002", customer, variant, 1, OrderStatus.DELIVERED, "PAID");
            // Order 3: PENDING_CONFIRMATION (shows pending alert on dashboard)
            Order pendingOrder = buildSampleOrder(
                    "UTE-2026-0003", customer, variant, 1, OrderStatus.PENDING_CONFIRMATION, "UNPAID");
            // Order 4: SHIPPED
            Order shippedOrder = buildSampleOrder(
                    "UTE-2026-0004", customer, variant, 3, OrderStatus.SHIPPED, "UNPAID");

            orderRepository.saveAll(List.of(deliveredOrder, deliveredOrder2, pendingOrder, shippedOrder));

            if (notificationRepository.count() == 0) {
                notificationRepository.saveAll(List.of(
                        Notification.builder()
                                .user(customer)
                                .audience(NotificationAudience.USER)
                                .type(NotificationType.ORDER_STATUS_CHANGED)
                                .referenceId(deliveredOrder.getId())
                                .referenceUrl("/account/reviews")
                                .title("Đơn hàng #UTE-2026-0001 đã giao thành công")
                                .message("Đơn hàng của bạn đã được giao. Hãy chia sẻ đánh giá sản phẩm để nhận ưu đãi!")
                                .build(),
                        Notification.builder()
                                .user(null)
                                .audience(NotificationAudience.ADMIN)
                                .type(NotificationType.NEW_ORDER)
                                .referenceId(pendingOrder.getId())
                                .referenceUrl("/admin/dashboard")
                                .title("Đơn hàng mới #UTE-2026-0003")
                                .message("Có đơn hàng mới đang chờ quản trị viên xác nhận.")
                                .build()
                ));
            }

            log.info("M4DemoDataInitializer populated 4 sample orders and initial notifications for demo.");
        } catch (Exception ex) {
            log.warn("M4DemoDataInitializer skipped: {}", ex.getMessage());
        }
    }

    private Order buildSampleOrder(
            String code, User customer, ProductVariant variant, int qty, OrderStatus status, String paymentStatus) {
        BigDecimal unitPrice = variant.getPrice();
        BigDecimal total = unitPrice.multiply(BigDecimal.valueOf(qty));

        Order order = Order.builder()
                .orderCode(code)
                .user(customer)
                .status(status)
                .paymentMethod("COD")
                .paymentStatus(paymentStatus)
                .subtotal(total)
                .discountAmount(BigDecimal.ZERO)
                .shippingFee(BigDecimal.ZERO)
                .totalAmount(total)
                .recipientName(customer.getFullName())
                .recipientPhone(customer.getPhone() != null ? customer.getPhone() : "0912345678")
                .shippingAddress("Số 1 Võ Văn Ngân, TP. Thủ Đức, TP.HCM")
                .orderNote("Đơn hàng mẫu UTECommerce")
                .build();

        OrderItem item = OrderItem.builder()
                .order(order)
                .variant(variant)
                .skuSnapshot(variant.getSku())
                .productNameSnapshot(variant.getProduct().getName())
                .sizeSnapshot(variant.getSize())
                .colorSnapshot(variant.getColor())
                .quantity(qty)
                .unitPrice(unitPrice)
                .lineTotal(total)
                .build();

        order.getItems().add(item);
        return order;
    }
}
