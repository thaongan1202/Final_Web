package com.utecommerce.config;

import com.utecommerce.entity.Commission;
import com.utecommerce.entity.Notification;
import com.utecommerce.entity.NotificationAudience;
import com.utecommerce.entity.NotificationType;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderItem;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.entity.Promotion;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.ShippingCarrier;
import com.utecommerce.entity.Store;
import com.utecommerce.entity.StoreStatus;
import com.utecommerce.entity.User;
import com.utecommerce.repository.CommissionRepository;
import com.utecommerce.repository.NotificationRepository;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.ProductVariantRepository;
import com.utecommerce.repository.PromotionRepository;
import com.utecommerce.repository.ShippingCarrierRepository;
import com.utecommerce.repository.StoreRepository;
import com.utecommerce.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Seeds sample multi-vendor marketplace data (Manager/Vendor/Shipper accounts, Commissions,
 * Shipping Carriers, Active & Pending Stores, Platform Promotions, and sample Orders) on a local
 * database so all M4 & Marketplace features can be demonstrated immediately. Disabled in 'test' profile.
 */
@Component
@Profile("!test")
@RequiredArgsConstructor
@Slf4j
public class M4DemoDataInitializer {

    private final UserRepository userRepository;
    private final CommissionRepository commissionRepository;
    private final ShippingCarrierRepository carrierRepository;
    private final StoreRepository storeRepository;
    private final PromotionRepository promotionRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final OrderRepository orderRepository;
    private final NotificationRepository notificationRepository;
    private final PasswordEncoder passwordEncoder;

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seedDemoData() {
        try {
            User manager = ensureRoleUser("manager@utecommerce.com", "manager123", "Quản lý Sàn UTE", Role.ROLE_MANAGER);
            User vendor = ensureRoleUser("vendor@utecommerce.com", "vendor123", "Chủ Shop UTE Official", Role.ROLE_VENDOR);
            User pendingOwner = ensureRoleUser("seller2@utecommerce.com", "seller123", "Nguyễn Thời Trang Trẻ", Role.ROLE_USER);
            User shipper = ensureRoleUser("shipper@utecommerce.com", "shipper123", "Tài Xế Giao Nhanh UTE", Role.ROLE_SHIPPER);
            log.debug("Ensured marketplace demo accounts (manager={}, shipper={})", manager.getEmail(), shipper.getEmail());

            Commission basicComm = ensureCommission("Gói Tiêu Chuẩn (5%)", new BigDecimal("5.00"),
                    "Chiết khấu cơ bản 5% cho cửa hàng thông thường");
            Commission mallComm = ensureCommission("Gói UTE Mall (8%)", new BigDecimal("8.00"),
                    "Chiết khấu 8% dành cho gian hàng chính hãng UTE Mall");

            ShippingCarrier ghn = ensureCarrier("Giao Hàng Nhanh (GHN)", new BigDecimal("25000"), 2,
                    "Giao hỏa tốc nội thành TP.HCM & toàn quốc");
            ensureCarrier("Giao Hàng Tiết Kiệm (GHTK)", new BigDecimal("18000"), 4,
                    "Tiết kiệm chi phí vận chuyển cho sinh viên");
            ensureCarrier("Viettel Post", new BigDecimal("22000"), 3,
                    "Mạng lưới bưu cục phủ sóng 63 tỉnh thành");

            Store officialStore = storeRepository.findBySlug("ute-official-store")
                    .orElseGet(() -> storeRepository.save(Store.builder()
                            .name("UTE Official Store")
                            .slug("ute-official-store")
                            .description("Gian hàng đồng phục & thời trang sinh viên HCMUTE chính hãng.")
                            .owner(vendor)
                            .commission(mallComm)
                            .status(StoreStatus.ACTIVE)
                            .isOpen(true)
                            .ratingAvg(4.9)
                            .build()));

            storeRepository.findBySlug("saigon-streetwear-lab")
                    .orElseGet(() -> storeRepository.save(Store.builder()
                            .name("Saigon Streetwear Lab")
                            .slug("saigon-streetwear-lab")
                            .description("Local brand áo thun boxy & hoodie trẻ trung đang chờ duyệt mở shop.")
                            .owner(pendingOwner)
                            .commission(basicComm)
                            .status(StoreStatus.PENDING)
                            .isOpen(true)
                            .build()));

            ensurePlatformPromotions();

            List<Product> products = productRepository.findAll();
            if (products.isEmpty()) {
                return;
            }
            Product firstProduct = products.get(0);
            if (firstProduct.getStore() == null || firstProduct.getSoldCount() == null || firstProduct.getSoldCount() < 15) {
                firstProduct.setStore(officialStore);
                firstProduct.setSoldCount(28);
                firstProduct.setApproved(true);
                productRepository.save(firstProduct);
            }

            List<ProductVariant> variants = variantRepository.findByProductIdAndActiveTrue(firstProduct.getId());
            if (variants.isEmpty()) {
                return;
            }
            ProductVariant variant = variants.get(0);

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

            User customer = userRepository.findByEmail("user@utecommerce.com").orElse(null);
            if (customer == null) {
                return;
            }

            if (orderRepository.count() == 0) {
                Order delivered1 = buildSampleOrder(
                        "UTE-2026-0001", customer, officialStore, ghn, shipper, variant, 2, OrderStatus.DELIVERED, "PAID");
                Order delivered2 = buildSampleOrder(
                        "UTE-2026-0002", customer, officialStore, ghn, shipper, variant, 1, OrderStatus.DELIVERED, "PAID");
                Order pendingOrder = buildSampleOrder(
                        "UTE-2026-0003", customer, officialStore, ghn, null, variant, 1, OrderStatus.PENDING_CONFIRMATION, "UNPAID");
                Order shippedOrder = buildSampleOrder(
                        "UTE-2026-0004", customer, officialStore, ghn, shipper, variant, 3, OrderStatus.SHIPPED, "UNPAID");

                orderRepository.saveAll(List.of(delivered1, delivered2, pendingOrder, shippedOrder));

                if (notificationRepository.count() == 0) {
                    notificationRepository.saveAll(List.of(
                            Notification.builder()
                                    .user(customer)
                                    .audience(NotificationAudience.USER)
                                    .type(NotificationType.ORDER_STATUS_CHANGED)
                                    .referenceId(delivered1.getId())
                                    .referenceUrl("/account/reviews")
                                    .title("Đơn hàng #UTE-2026-0001 đã giao thành công")
                                    .message("Hãy đánh giá sản phẩm (≥ 50 ký tự, kèm ảnh/video) để chia sẻ trải nghiệm!")
                                    .build(),
                            Notification.builder()
                                    .user(null)
                                    .audience(NotificationAudience.ADMIN)
                                    .type(NotificationType.NEW_ORDER)
                                    .referenceId(pendingOrder.getId())
                                    .referenceUrl("/admin/stores")
                                    .title("Shop mới Saigon Streetwear Lab chờ duyệt")
                                    .message("Có yêu cầu đăng ký mở cửa hàng mới đang chờ Manager/Admin phê duyệt.")
                                    .build()
                    ));
                }
            } else {
                // Backfill store & commission onto existing sample orders created in Phase 1
                List<Order> existingOrders = orderRepository.findAll();
                for (Order ord : existingOrders) {
                    if (ord.getStore() == null) {
                        ord.setStore(officialStore);
                        ord.setShippingCarrier(ghn);
                        BigDecimal rate = mallComm.getRatePercent();
                        BigDecimal commAmt = ord.getSubtotal().multiply(rate)
                                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                        ord.setCommissionAmount(commAmt);
                        ord.setStoreNetAmount(ord.getSubtotal().subtract(commAmt));
                        orderRepository.save(ord);
                    }
                }
            }
        } catch (Exception ex) {
            log.warn("M4DemoDataInitializer skipped or partially applied: {}", ex.getMessage());
        }
    }

    private User ensureRoleUser(String email, String rawPass, String fullName, Role role) {
        return userRepository.findByEmail(email).orElseGet(() -> userRepository.save(User.builder()
                .email(email)
                .password(passwordEncoder.encode(rawPass))
                .fullName(fullName)
                .phone("0909123456")
                .role(role)
                .active(true)
                .emailVerified(true)
                .build()));
    }

    private Commission ensureCommission(String name, BigDecimal rate, String desc) {
        return commissionRepository.findByNameIgnoreCase(name)
                .orElseGet(() -> commissionRepository.save(Commission.builder()
                        .name(name)
                        .ratePercent(rate)
                        .description(desc)
                        .active(true)
                        .build()));
    }

    private ShippingCarrier ensureCarrier(String name, BigDecimal fee, int days, String desc) {
        return carrierRepository.findByNameIgnoreCase(name)
                .orElseGet(() -> carrierRepository.save(ShippingCarrier.builder()
                        .name(name)
                        .baseFee(fee)
                        .estimatedDays(days)
                        .description(desc)
                        .active(true)
                        .build()));
    }

    private void ensurePlatformPromotions() {
        LocalDateTime now = LocalDateTime.now();
        if (!promotionRepository.existsByCodeIgnoreCase("UTE2026")) {
            promotionRepository.save(Promotion.builder()
                    .code("UTE2026")
                    .title("Ưu đãi 20% Tân Sinh Viên HCMUTE")
                    .scope(Promotion.PromotionScope.PLATFORM)
                    .discountType(Promotion.DiscountType.PERCENTAGE)
                    .percentValue(20)
                    .maxDiscount(new BigDecimal("100000"))
                    .minOrderAmount(new BigDecimal("150000"))
                    .startsAt(now.minusDays(5))
                    .endsAt(now.plusMonths(3))
                    .usageLimit(500)
                    .active(true)
                    .build());
        }
        if (!promotionRepository.existsByCodeIgnoreCase("FREESHIPUTE")) {
            promotionRepository.save(Promotion.builder()
                    .code("FREESHIPUTE")
                    .title("Miễn giảm 25.000đ phí vận chuyển toàn sàn")
                    .scope(Promotion.PromotionScope.PLATFORM)
                    .discountType(Promotion.DiscountType.SHIPPING_DISCOUNT)
                    .fixedAmount(new BigDecimal("25000"))
                    .minOrderAmount(new BigDecimal("100000"))
                    .startsAt(now.minusDays(5))
                    .endsAt(now.plusMonths(3))
                    .usageLimit(1000)
                    .active(true)
                    .build());
        }
    }

    private Order buildSampleOrder(
            String code, User customer, Store store, ShippingCarrier carrier, User shipper,
            ProductVariant variant, int qty, OrderStatus status, String paymentStatus) {
        BigDecimal unitPrice = variant.getPrice();
        BigDecimal subtotal = unitPrice.multiply(BigDecimal.valueOf(qty));
        BigDecimal shipFee = carrier != null ? carrier.getBaseFee() : BigDecimal.ZERO;
        BigDecimal rate = (store != null && store.getCommission() != null)
                ? store.getCommission().getRatePercent() : new BigDecimal("5.00");
        BigDecimal commAmt = subtotal.multiply(rate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal storeNet = subtotal.subtract(commAmt);

        Order order = Order.builder()
                .orderCode(code)
                .orderGroupCode("GRP-" + code)
                .user(customer)
                .store(store)
                .shippingCarrier(carrier)
                .shipper(shipper)
                .status(status)
                .paymentMethod("COD")
                .paymentStatus(paymentStatus)
                .subtotal(subtotal)
                .discountAmount(BigDecimal.ZERO)
                .shippingFee(shipFee)
                .shippingDiscount(BigDecimal.ZERO)
                .commissionAmount(commAmt)
                .storeNetAmount(storeNet)
                .totalAmount(subtotal.add(shipFee))
                .recipientName(customer.getFullName())
                .recipientPhone(customer.getPhone() != null ? customer.getPhone() : "0912345678")
                .shippingAddress("Số 1 Võ Văn Ngân, TP. Thủ Đức, TP.HCM")
                .orderNote("Đơn hàng mẫu Sàn UTECommerce")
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
                .lineTotal(subtotal)
                .build();

        order.getItems().add(item);
        return order;
    }
}
