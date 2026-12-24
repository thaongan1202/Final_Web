package com.utecommerce.m3;

import com.utecommerce.dto.order.CheckoutRequest;
import com.utecommerce.entity.*;
import com.utecommerce.repository.*;
import com.utecommerce.service.CartService;
import com.utecommerce.service.OrderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Dữ liệu dùng chung: 2 shop (A chiết khấu 5%, B không gói), mỗi shop 1 sản phẩm, phí ship 20.000đ. */
@SpringBootTest(properties = {
        "payment.vnpay.tmn-code=TESTCODE",
        "payment.vnpay.hash-secret=vnpay-test-secret",
        "payment.momo.partner-code=TESTPARTNER",
        "payment.momo.access-key=momo-test-access",
        "payment.momo.secret-key=momo-test-secret"})
@ActiveProfiles("test")
abstract class M3TestSupport {

    static final String VNPAY_SECRET = "vnpay-test-secret";
    static final String MOMO_ACCESS = "momo-test-access";
    static final String MOMO_SECRET = "momo-test-secret";

    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired UserRepository userRepository;
    @Autowired StoreRepository storeRepository;
    @Autowired CommissionRepository commissionRepository;
    @Autowired ProductRepository productRepository;
    @Autowired ProductVariantRepository variantRepository;
    @Autowired ShippingCarrierRepository carrierRepository;
    @Autowired PromotionRepository promotionRepository;
    @Autowired OrderRepository orderRepository;
    @Autowired PaymentRepository paymentRepository;
    @Autowired WalletTransactionRepository walletTransactionRepository;
    @Autowired CartRepository cartRepository;
    @Autowired CartItemRepository cartItemRepository;
    @Autowired ReturnRequestRepository returnRequestRepository;
    @Autowired ReviewRepository reviewRepository;
    @Autowired NotificationRepository notificationRepository;
    @Autowired JdbcTemplate jdbcTemplate;

    String uid;
    User customer;
    User otherCustomer;
    User admin;
    User vendorA;
    User shipper;
    Store storeA;
    Store storeB;
    ProductVariant variantA; // 100.000đ, tồn 10
    ProductVariant variantB; // 50.000đ, tồn 10
    ShippingCarrier carrier;

    @BeforeEach
    void setUpData() {
        cleanUp();
        uid = UUID.randomUUID().toString().substring(0, 8);
        customer = newUser("customer", Role.ROLE_USER);
        otherCustomer = newUser("other", Role.ROLE_USER);
        admin = newUser("admin", Role.ROLE_ADMIN);
        vendorA = newUser("vendor-a", Role.ROLE_VENDOR);
        User vendorB = newUser("vendor-b", Role.ROLE_VENDOR);
        shipper = newUser("shipper", Role.ROLE_SHIPPER);

        Commission commission = commissionRepository.save(Commission.builder()
                .name("Gói 5% " + uid).ratePercent(new BigDecimal("5.00")).build());
        storeA = newStore("A", vendorA, commission);
        storeB = newStore("B", vendorB, null);
        variantA = newVariant(storeA, "A", "100000", 10);
        variantB = newVariant(storeB, "B", "50000", 10);
        carrier = carrierRepository.save(ShippingCarrier.builder()
                .name("GHN " + uid).baseFee(new BigDecimal("20000")).build());
    }

    /** H2 dùng chung cho cả bộ test nên dọn cả sau khi chạy, tránh ảnh hưởng test của thành viên khác. */
    @AfterEach
    void cleanUp() {
        reviewRepository.deleteAll();
        returnRequestRepository.deleteAll();
        notificationRepository.deleteAll();
        walletTransactionRepository.deleteAll();
        paymentRepository.deleteAll();
        orderRepository.deleteAll();
        cartItemRepository.deleteAll();
        cartRepository.deleteAll();
        promotionRepository.deleteAll();
    }

    User newUser(String name, Role role) {
        return userRepository.save(User.builder()
                .email("m3-" + name + "-" + uid + "@test.com").password("encoded")
                .fullName("M3 " + name).phone("0912345678").role(role).build());
    }

    private Store newStore(String name, User owner, Commission commission) {
        return storeRepository.save(Store.builder()
                .name("Shop " + name + " " + uid).slug("shop-" + name.toLowerCase() + "-" + uid)
                .owner(owner).commission(commission).status(StoreStatus.ACTIVE).build());
    }

    private ProductVariant newVariant(Store store, String name, String price, int stock) {
        Product product = productRepository.save(Product.builder()
                .name("Áo " + name + " " + uid).slug("ao-" + name.toLowerCase() + "-" + uid)
                .basePrice(new BigDecimal(price)).store(store).build());
        return variantRepository.save(ProductVariant.builder()
                .product(product).sku("SKU-" + name + "-" + uid).size("M").color("Đen")
                .price(new BigDecimal(price)).stockQuantity(stock).build());
    }

    Promotion newVoucher(String code, Store store, Promotion.DiscountType type, Integer percent, String fixed, Integer limit) {
        return promotionRepository.save(Promotion.builder()
                .code(code).title(code).store(store)
                .scope(store == null ? Promotion.PromotionScope.PLATFORM : Promotion.PromotionScope.SHOP)
                .discountType(type).percentValue(percent)
                .fixedAmount(fixed == null ? null : new BigDecimal(fixed))
                .startsAt(LocalDateTime.now().minusDays(1)).endsAt(LocalDateTime.now().plusDays(1))
                .usageLimit(limit).build());
    }

    CheckoutRequest request(PaymentMethod method) {
        return CheckoutRequest.builder()
                .recipientName("Nguyễn Văn A").recipientPhone("0912345678")
                .shippingAddress("Số 1 Võ Văn Ngân, Thủ Đức").carrierId(carrier.getId())
                .paymentMethod(method).build();
    }

    /** Đặt 1 đơn ở Shop A. */
    Order placeOrderA(int quantity, PaymentMethod method) {
        cartService.addToCart(customer.getId(), variantA.getId(), quantity);
        List<Order> orders = orderService.placeOrder(customer.getId(), request(method));
        return orders.get(0);
    }

    void moveTo(Order order, User actor, OrderStatus... statuses) {
        for (OrderStatus status : statuses) {
            orderService.updateOrderStatus(order.getId(), status, actor.getId(), "test");
        }
    }

    Order deliver(Order order) {
        moveTo(order, admin, OrderStatus.CONFIRMED, OrderStatus.READY_FOR_PICKUP);
        orderService.assignShipper(order.getId(), shipper.getId(), admin.getId());
        moveTo(order, shipper, OrderStatus.PICKED_UP, OrderStatus.SHIPPED, OrderStatus.DELIVERED);
        return reload(order);
    }

    Order reload(Order order) {
        return orderRepository.findById(order.getId()).orElseThrow();
    }

    int stock(ProductVariant variant) {
        return variantRepository.findById(variant.getId()).orElseThrow().getStockQuantity();
    }

    int usage(String code) {
        return promotionRepository.findByCodeAndActiveTrue(code).orElseThrow().getUsageCount();
    }

    BigDecimal wallet(User user) {
        return userRepository.findById(user.getId()).orElseThrow().getWalletBalance();
    }

    BigDecimal wallet(Store store) {
        return storeRepository.findById(store.getId()).orElseThrow().getWalletBalance();
    }
}
