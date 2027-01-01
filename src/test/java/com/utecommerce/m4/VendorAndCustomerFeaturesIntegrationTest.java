package com.utecommerce.m4;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.config.TiDBCompatibleMySQLDialect;
import com.utecommerce.dto.admin.PlatformPromotionRequest;
import com.utecommerce.dto.auth.RegisterRequest;
import com.utecommerce.dto.order.CheckoutRequest;
import com.utecommerce.dto.vendor.StoreRegisterRequest;
import com.utecommerce.dto.vendor.VendorProductRequest;
import com.utecommerce.dto.vendor.VendorRevenueSummaryDTO;
import com.utecommerce.entity.Address;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.OtpToken;
import com.utecommerce.entity.OtpType;
import com.utecommerce.entity.PaymentMethod;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductImage;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.entity.Promotion;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.ShippingCarrier;
import com.utecommerce.entity.Store;
import com.utecommerce.entity.StoreStatus;
import com.utecommerce.entity.User;
import com.utecommerce.repository.AddressRepository;
import com.utecommerce.repository.OtpTokenRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.ProductVariantRepository;
import com.utecommerce.repository.ShippingCarrierRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.AccountIdentityService;
import com.utecommerce.service.AdminMarketplaceService;
import com.utecommerce.service.CartService;
import com.utecommerce.service.CustomerEngagementService;
import com.utecommerce.service.OrderService;
import com.utecommerce.service.UserService;
import com.utecommerce.service.VendorService;
import com.utecommerce.service.impl.CancelRequestTimeoutScheduler;
import com.utecommerce.service.impl.UnverifiedAccountScheduler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class VendorAndCustomerFeaturesIntegrationTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UserService userService;
    @Autowired
    private AccountIdentityService accountIdentityService;
    @Autowired
    private OtpTokenRepository otpTokenRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductVariantRepository productVariantRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private VendorService vendorService;
    @Autowired
    private AdminMarketplaceService adminMarketplaceService;
    @Autowired
    private CustomerEngagementService engagementService;
    @Autowired
    private UnverifiedAccountScheduler unverifiedAccountScheduler;
    @Autowired
    private CancelRequestTimeoutScheduler cancelRequestTimeoutScheduler;
    @Autowired
    private CartService cartService;
    @Autowired
    private OrderService orderService;
    @Autowired
    private ShippingCarrierRepository shippingCarrierRepository;
    @Autowired
    private AddressRepository addressRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    @DisplayName("FEAT-T01: Registration sends Email OTP and activates account upon valid OTP")
    void registrationOtpActivationFlow() {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        String email = "otp-" + uid + "@test.com";

        RegisterRequest req = new RegisterRequest();
        req.setUsername("otpuser" + uid);
        req.setFullName("Người Dùng OTP");
        req.setEmail(email);
        req.setPhone("0901234567");
        req.setPassword("secret123");
        req.setConfirmPassword("secret123");

        User registered = userService.register(req);
        assertThat(registered.getEmailVerified()).isFalse();

        OtpToken token = otpTokenRepository
                .findTopByEmailAndOtpTypeAndUsedFalseOrderByCreatedAtDesc(email, OtpType.REGISTER)
                .orElseThrow();
        assertThat(token.getOtpCode()).hasSize(6);

        boolean verified = accountIdentityService.verifyRegistrationOtp(email, token.getOtpCode());
        assertThat(verified).isTrue();

        User activated = userRepository.findByEmail(email).orElseThrow();
        assertThat(activated.getEmailVerified()).isTrue();
    }

    @Test
    @DisplayName("FEAT-T02: Full Vendor lifecycle (register -> admin approve -> product, shop promo, revenue, storefront, wishlist/view/follow)")
    void fullVendorAndEngagementLifecycle() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        User seller = userRepository.save(User.builder()
                .username("seller" + uid)
                .email("seller-" + uid + "@test.com")
                .password("encoded")
                .fullName("Chủ Shop " + uid)
                .role(Role.ROLE_USER)
                .active(true)
                .emailVerified(true)
                .build());

        Store registered = vendorService.registerStore(seller.getId(), StoreRegisterRequest.builder()
                .name("UTE Fashion " + uid)
                .description("Cửa hàng thời trang sinh viên UTE")
                .build());
        assertThat(registered.getStatus()).isEqualTo(StoreStatus.PENDING);

        Store approved = adminMarketplaceService.approveStore(registered.getId(), null, "Duyệt mở shop");
        assertThat(approved.getStatus()).isEqualTo(StoreStatus.ACTIVE);

        User upgradedSeller = userRepository.findById(seller.getId()).orElseThrow();
        assertThat(upgradedSeller.getRole()).isEqualTo(Role.ROLE_VENDOR);

        Product createdProd = vendorService.saveMyProduct(seller.getId(), null, VendorProductRequest.builder()
                .name("Áo Hoodie UTE " + uid)
                .basePrice(new BigDecimal("350000"))
                .defaultSize("L")
                .defaultColor("Xanh")
                .initialStock(25)
                .build(), null);
        assertThat(createdProd.getId()).isNotNull();
        assertThat(createdProd.getStore().getId()).isEqualTo(approved.getId());

        Promotion shopPromo = vendorService.createMyStorePromotion(seller.getId(), PlatformPromotionRequest.builder()
                .code("SHOP" + uid.toUpperCase())
                .title("Giảm 15% cho khách Shop")
                .discountType(Promotion.DiscountType.PERCENTAGE)
                .percentValue(15)
                .minOrderAmount(new BigDecimal("200000"))
                .startsAt(LocalDateTime.now().minusHours(1))
                .endsAt(LocalDateTime.now().plusDays(10))
                .active(true)
                .build());
        assertThat(shopPromo.getScope()).isEqualTo(Promotion.PromotionScope.SHOP);

        VendorRevenueSummaryDTO revenue = vendorService.getMyStoreRevenueSummary(seller.getId());
        assertThat(revenue.getProductCount()).isEqualTo(1);

        // Customer engagement: Wishlist, Viewed, Store Follow
        assertThat(engagementService.toggleWishlist(seller.getId(), createdProd.getId())).isTrue();
        assertThat(engagementService.isWishlisted(seller.getId(), createdProd.getId())).isTrue();
        engagementService.recordProductView(seller.getId(), createdProd.getId());
        assertThat(engagementService.getViewedProducts(seller.getId())).hasSize(1);
        assertThat(engagementService.toggleStoreFollow(seller.getId(), approved.getId())).isTrue();
        assertThat(engagementService.countStoreFollowers(approved.getId())).isEqualTo(1);

        // Public Storefront & Vendor portal pages render 200 OK
        mockMvc.perform(get("/stores")).andExpect(status().isOk());
        mockMvc.perform(get("/stores/" + approved.getSlug())).andExpect(status().isOk());

        for (String vendorPath : List.of(
                "/vendor/dashboard",
                "/vendor/store",
                "/vendor/products",
                "/vendor/orders",
                "/vendor/returns",
                "/vendor/promotions",
                "/vendor/revenue")) {
            mockMvc.perform(get(vendorPath).with(user(upgradedSeller.getEmail()).roles("VENDOR")))
                    .andExpect(status().isOk());
        }
    }

    @Test
    @WithMockUser(username = "guest@test.com", roles = "USER")
    @DisplayName("FEAT-T03: Guest homepage & User Top 20 paginated tabs render 200 OK")
    void guestHomeAndTop20PagesRender() throws Exception {
        mockMvc.perform(get("/")).andExpect(status().isOk());
        for (String tab : List.of("newest", "bestselling", "toprated", "mostwishlisted")) {
            mockMvc.perform(get("/products/top").param("tab", tab).param("page", "0"))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(get("/verify-otp")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("FEAT-T04: Unverified login redirects cleanly and re-registering an unverified email succeeds & activates")
    void unverifiedLoginAndReRegistrationFlow() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        String email = "recheck-" + uid + "@gmail.com";

        mockMvc.perform(post("/register").with(csrf())
                        .param("username", "first" + uid)
                        .param("fullName", "Lần Đầu Chưa Xác Thực")
                        .param("email", email)
                        .param("phone", "0901112223")
                        .param("password", "secret123")
                        .param("confirmPassword", "secret123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/verify-otp?email=*"));

        assertThat(userRepository.findByEmail(email)).isPresent()
                .get()
                .satisfies(u -> assertThat(u.getEmailVerified()).isFalse());

        // Attempting to login before verifying OTP sends user back to /login?unverified=true&email=...
        mockMvc.perform(post("/login").with(csrf())
                        .param("username", email)
                        .param("password", "secret123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/login?unverified=true&email=*"));

        mockMvc.perform(get("/login").param("unverified", "true").param("email", email))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Xác thực OTP ngay")));

        // Customer returns days later and registers again with the exact same Gmail
        mockMvc.perform(post("/register").with(csrf())
                        .param("username", "second" + uid)
                        .param("fullName", "Đăng Ký Lại Thành Công")
                        .param("email", email)
                        .param("phone", "0909998887")
                        .param("password", "newpass123")
                        .param("confirmPassword", "newpass123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/verify-otp?email=*"));

        User replaced = userRepository.findByEmail(email).orElseThrow();
        assertThat(replaced.getUsername()).isEqualTo("second" + uid);
        assertThat(replaced.getEmailVerified()).isFalse();

        OtpToken freshOtp = otpTokenRepository
                .findTopByEmailAndOtpTypeAndUsedFalseOrderByCreatedAtDesc(email, OtpType.REGISTER)
                .orElseThrow();
        assertThat(accountIdentityService.verifyRegistrationOtp(email, freshOtp.getOtpCode())).isTrue();
        assertThat(userRepository.findByEmail(email).orElseThrow().getEmailVerified()).isTrue();
    }

    @Test
    @DisplayName("FEAT-T05: UnverifiedAccountScheduler deletes expired unverified accounts and keeps verified accounts")
    void expiredUnverifiedAccountsArePurged() {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        String expiredEmail = "expired-" + uid + "@gmail.com";

        RegisterRequest req = new RegisterRequest();
        req.setUsername("exp" + uid);
        req.setFullName("Tài Khoản Hết Hạn");
        req.setEmail(expiredEmail);
        req.setPhone("0905556667");
        req.setPassword("secret123");
        req.setConfirmPassword("secret123");

        User unverified = userService.register(req);
        jdbcTemplate.update(
                "UPDATE users SET created_at = ? WHERE id = ?",
                Timestamp.valueOf(LocalDateTime.now().minusHours(2)),
                unverified.getId()
        );

        int purged = unverifiedAccountScheduler.purgeExpiredUnverifiedAccounts();
        assertThat(purged).isGreaterThanOrEqualTo(1);
        assertThat(userRepository.findByEmail(expiredEmail)).isEmpty();
        assertThat(userRepository.findByEmail("admin@utecommerce.com")).isPresent();
    }

    @Test
    @DisplayName("FEAT-T06: Static JS for password toggle & product variant picker are served and product detail renders 200 OK")
    void staticJsAndProductDetailRender() throws Exception {
        mockMvc.perform(get("/js/main.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-toggle-password")));

        mockMvc.perform(get("/js/catalog-detail.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("size-option-btn")))
                .andExpect(content().string(containsString("qtyIncreaseBtn")));

        mockMvc.perform(get("/products/ao-thun-nam-cotton-oversize-ute"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/js/catalog-detail.js")))
                .andExpect(content().string(containsString("selectedVariantId")))
                .andExpect(content().string(containsString("uteMobileStickyBar")));
    }

    @Test
    @DisplayName("FEAT-T07: Redesigned storefront theme CSS, pages & Buy Now redirect to checkout work cleanly")
    void redesignedStorefrontAndBuyNowFlow() throws Exception {
        mockMvc.perform(get("/css/style.css"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("--ute-ivory")))
                .andExpect(content().string(containsString(".ute-product-card")));

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ute-hero-section")))
                .andExpect(content().string(containsString("ute-trust-bar")));

        mockMvc.perform(get("/products")).andExpect(status().isOk());
        mockMvc.perform(get("/stores")).andExpect(status().isOk());
        mockMvc.perform(get("/login")).andExpect(status().isOk())
                .andExpect(content().string(containsString("ute-auth-card")));
        mockMvc.perform(get("/register")).andExpect(status().isOk())
                .andExpect(content().string(containsString("ute-auth-card")));

        ProductVariant variant = productVariantRepository.findAll().stream()
                .filter(v -> Boolean.TRUE.equals(v.getActive()) && v.getStockQuantity() > 0)
                .findFirst()
                .orElseThrow();

        mockMvc.perform(post("/cart/add").with(csrf()).with(user("user@utecommerce.com").roles("USER"))
                        .param("variantId", String.valueOf(variant.getId()))
                        .param("quantity", "1")
                        .param("buyNow", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/checkout"));
    }

    @Test
    @DisplayName("FEAT-T08: Admin-pinned active Hero Campaign renders on Home, auto-hides on unpin/expiry, and Product Detail shows Store Bar")
    void adminPinnedHeroCampaignAndProductStoreBar() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        String activeCode = "CAMP" + uid;
        String expiredCode = "OLD" + uid;

        Promotion pinned = adminMarketplaceService.savePlatformPromotion(null, PlatformPromotionRequest.builder()
                .code(activeCode)
                .title("SIÊU HỘI KHAI GIẢNG " + uid)
                .bannerSubtitle("Ưu đãi đặc biệt sinh viên HCMUTE")
                .bannerTheme(Promotion.BannerTheme.EMERALD)
                .featuredOnHome(true)
                .discountType(Promotion.DiscountType.PERCENTAGE)
                .percentValue(25)
                .minOrderAmount(new BigDecimal("100000"))
                .startsAt(LocalDateTime.now().minusHours(2))
                .endsAt(LocalDateTime.now().plusDays(5))
                .active(true)
                .build());

        adminMarketplaceService.savePlatformPromotion(null, PlatformPromotionRequest.builder()
                .code(expiredCode)
                .title("CHIẾN DỊCH CŨ ĐÃ HẾT HẠN " + uid)
                .bannerTheme(Promotion.BannerTheme.RED)
                .featuredOnHome(true)
                .discountType(Promotion.DiscountType.PERCENTAGE)
                .percentValue(30)
                .minOrderAmount(BigDecimal.ZERO)
                .startsAt(LocalDateTime.now().minusDays(10))
                .endsAt(LocalDateTime.now().minusDays(1))
                .active(true)
                .build());

        // Active pinned campaign shows on Home, expired pinned campaign is automatically hidden
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("SIÊU HỘI KHAI GIẢNG " + uid)))
                .andExpect(content().string(containsString("uq-theme-EMERALD")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("CHIẾN DỊCH CŨ ĐÃ HẾT HẠN " + uid))));

        // Admin unpins campaign via /admin/promotions/{id}/toggle-banner -> disappears from Home immediately
        mockMvc.perform(post("/admin/promotions/" + pinned.getId() + "/toggle-banner")
                        .with(csrf())
                        .with(user("admin@utecommerce.com").roles("ADMIN")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/promotions"));

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("SIÊU HỘI KHAI GIẢNG " + uid))));

        // Admin opens edit form and updates promotion title cleanly
        mockMvc.perform(get("/admin/promotions").param("editId", String.valueOf(pinned.getId()))
                        .with(user("admin@utecommerce.com").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Chỉnh sửa Mã Khuyến mãi")));

        mockMvc.perform(post("/admin/promotions").with(csrf()).with(user("admin@utecommerce.com").roles("ADMIN"))
                        .param("id", String.valueOf(pinned.getId()))
                        .param("code", activeCode)
                        .param("title", "ĐÃ SỬA TÊN CHIẾN DỊCH " + uid)
                        .param("discountType", "PERCENTAGE")
                        .param("percentValue", "25")
                        .param("minOrderAmount", "100000")
                        .param("startsAt", "2026-12-01T00:00")
                        .param("endsAt", "2027-01-31T23:59")
                        .param("bannerTheme", "NAVY")
                        .param("featuredOnHome", "true")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/promotions"));

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ĐÃ SỬA TÊN CHIẾN DỊCH " + uid)));

        // Lightweight keep-alive health check returns OK without touching DB
        mockMvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(content().string("OK"));
    }

    @Test
    @DisplayName("FEAT-T09: Shopee-style multi-stage cancel (auto quick-cancel on standard CONFIRMED, 1-time request while shipping/express)")
    void shopeeMultiStageOrderCancellationFlow() throws Exception {
        User customer = userRepository.findByEmail("user@utecommerce.com").orElseThrow();
        User admin = userRepository.findByEmail("admin@utecommerce.com").orElseThrow();
        User shipper = userRepository.findByEmail("shipper@utecommerce.com")
                .orElseGet(() -> userRepository.save(User.builder()
                        .username("shipper_test")
                        .email("shipper@utecommerce.com")
                        .password("$2a$10$dummyhashfortestonly1234567890123456789012345678901234")
                        .fullName("Shipper Test UTE")
                        .phone("0909888777")
                        .role(Role.ROLE_SHIPPER)
                        .active(true)
                        .emailVerified(true)
                        .build()));

        ProductVariant variant = productVariantRepository.findAll().stream()
                .filter(v -> Boolean.TRUE.equals(v.getActive()) && v.getStockQuantity() != null && v.getStockQuantity() >= 10)
                .findFirst()
                .orElseThrow();
        int stockBefore = variant.getStockQuantity();

        ShippingCarrier standardCarrier = shippingCarrierRepository.findAll().stream()
                .filter(c -> Boolean.TRUE.equals(c.getActive()) && c.getEstimatedDays() != null && c.getEstimatedDays() > 2
                        && (c.getName() == null || !c.getName().toLowerCase().contains("nhanh")))
                .findFirst()
                .orElseGet(() -> shippingCarrierRepository.save(ShippingCarrier.builder()
                        .name("Tiết Kiệm Chuẩn")
                        .baseFee(new BigDecimal("22000"))
                        .estimatedDays(4)
                        .active(true)
                        .build()));

        ShippingCarrier expressCarrier = shippingCarrierRepository.findAll().stream()
                .filter(c -> Boolean.TRUE.equals(c.getActive())
                        && ((c.getEstimatedDays() != null && c.getEstimatedDays() <= 2)
                        || (c.getName() != null && c.getName().toLowerCase().contains("nhanh"))))
                .findFirst()
                .orElseGet(() -> shippingCarrierRepository.save(ShippingCarrier.builder()
                        .name("Giao Hàng Nhanh Hỏa Tốc")
                        .baseFee(new BigDecimal("35000"))
                        .estimatedDays(1)
                        .active(true)
                        .build()));

        // Case 1: CONFIRMED + standard carrier + no voucher -> Auto quick-cancel immediately & restore stock
        cartService.addToCart(customer.getId(), variant.getId(), 1);
        Order standardConfirmed = orderService.placeOrder(customer.getId(), CheckoutRequest.builder()
                .recipientName("Sinh Vien UTE")
                .recipientPhone("0901234567")
                .shippingAddress("1 Vo Van Ngan, Thu Duc")
                .carrierId(standardCarrier.getId())
                .paymentMethod(PaymentMethod.COD)
                .build()).get(0);
        orderService.updateOrderStatus(standardConfirmed.getId(), OrderStatus.CONFIRMED, admin.getId(), "Shop xác nhận");

        mockMvc.perform(post("/orders/" + standardConfirmed.getOrderCode() + "/cancel-request")
                        .with(csrf())
                        .with(user("user@utecommerce.com").roles("USER"))
                        .param("reason", "Đổi địa chỉ giao hàng"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/orders/" + standardConfirmed.getOrderCode()));

        Order reloadedStandard = orderService.getOrderById(standardConfirmed.getId());
        assertThat(reloadedStandard.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(reloadedStandard.getCancelRequestStatus()).isEqualTo(Order.CancelRequestStatus.APPROVED);
        assertThat(productVariantRepository.findById(variant.getId()).orElseThrow().getStockQuantity()).isEqualTo(stockBefore);

        // Case 2: CONFIRMED + express carrier -> submits PENDING cancel request (does not auto-cancel)
        cartService.addToCart(customer.getId(), variant.getId(), 1);
        Order expressConfirmed = orderService.placeOrder(customer.getId(), CheckoutRequest.builder()
                .recipientName("Sinh Vien UTE")
                .recipientPhone("0901234567")
                .shippingAddress("1 Vo Van Ngan, Thu Duc")
                .carrierId(expressCarrier.getId())
                .paymentMethod(PaymentMethod.COD)
                .build()).get(0);
        orderService.updateOrderStatus(expressConfirmed.getId(), OrderStatus.CONFIRMED, admin.getId(), "Shop xác nhận");

        OrderService.CancelOutcome expressOutcome = orderService.requestOrderCancel(
                expressConfirmed.getId(), customer.getId(), "Đặt nhầm kích cỡ");
        assertThat(expressOutcome).isEqualTo(OrderService.CancelOutcome.REQUEST_SUBMITTED);
        assertThat(orderService.getOrderById(expressConfirmed.getId()).getStatus()).isEqualTo(OrderStatus.CONFIRMED);

        // Admin approves express cancel request -> CANCELLED & stock restored
        mockMvc.perform(post("/admin/orders/" + expressConfirmed.getId() + "/cancel-request")
                        .with(csrf())
                        .with(user("admin@utecommerce.com").roles("ADMIN"))
                        .param("approve", "true")
                        .param("note", "Đồng ý hỗ trợ hủy trước khi xuất kho"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/orders/" + expressConfirmed.getId()));

        Order approvedExpress = orderService.getOrderById(expressConfirmed.getId());
        assertThat(approvedExpress.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(approvedExpress.getCancelRequestStatus()).isEqualTo(Order.CancelRequestStatus.APPROVED);
        assertThat(productVariantRepository.findById(variant.getId()).orElseThrow().getStockQuantity()).isEqualTo(stockBefore);

        // Case 3: SHIPPED order -> max 1 cancel request; if rejected, order continues shipping and 2nd request is blocked
        cartService.addToCart(customer.getId(), variant.getId(), 1);
        Order shippedOrder = orderService.placeOrder(customer.getId(), CheckoutRequest.builder()
                .recipientName("Sinh Vien UTE")
                .recipientPhone("0901234567")
                .shippingAddress("1 Vo Van Ngan, Thu Duc")
                .carrierId(standardCarrier.getId())
                .paymentMethod(PaymentMethod.COD)
                .build()).get(0);
        orderService.updateOrderStatus(shippedOrder.getId(), OrderStatus.CONFIRMED, admin.getId(), "Xác nhận");
        orderService.updateOrderStatus(shippedOrder.getId(), OrderStatus.PROCESSING, admin.getId(), "Đóng gói");
        orderService.updateOrderStatus(shippedOrder.getId(), OrderStatus.READY_FOR_PICKUP, admin.getId(), "Chờ lấy");
        orderService.assignShipper(shippedOrder.getId(), shipper.getId(), admin.getId());
        orderService.updateOrderStatus(shippedOrder.getId(), OrderStatus.PICKED_UP, shipper.getId(), "Đã lấy");
        orderService.updateOrderStatus(shippedOrder.getId(), OrderStatus.SHIPPED, shipper.getId(), "Đang giao");

        mockMvc.perform(post("/orders/" + shippedOrder.getOrderCode() + "/cancel-request")
                        .with(csrf())
                        .with(user("user@utecommerce.com").roles("USER"))
                        .param("reason", "Đi công tác đột xuất không nhận được"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/orders/" + shippedOrder.getOrderCode()));

        mockMvc.perform(get("/orders/" + shippedOrder.getOrderCode())
                        .with(user("user@utecommerce.com").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("tối đa 48 giờ")));

        // Duplicate request while PENDING is rejected
        assertThatThrownBy(() -> orderService.requestOrderCancel(shippedOrder.getId(), customer.getId(), "Gửi lần 2"))
                .isInstanceOf(BusinessException.class);

        // Assigned shipper rejects cancel request -> order continues SHIPPED
        mockMvc.perform(post("/shipper/orders/" + shippedOrder.getId() + "/cancel-request")
                        .with(csrf())
                        .with(user("shipper@utecommerce.com").roles("SHIPPER"))
                        .param("approve", "false")
                        .param("note", "Kiện hàng đã tới trạm giao hàng cuối cùng"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/shipper/orders?tab=DELIVERING"));

        Order rejectedShipped = orderService.getOrderById(shippedOrder.getId());
        assertThat(rejectedShipped.getStatus()).isEqualTo(OrderStatus.SHIPPED);
        assertThat(rejectedShipped.getCancelRequestStatus()).isEqualTo(Order.CancelRequestStatus.REJECTED);

        mockMvc.perform(get("/orders/" + shippedOrder.getOrderCode())
                        .with(user("user@utecommerce.com").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Yêu cầu hủy đơn đã bị từ chối")));

        // Customer cannot submit a 2nd cancel request after rejection
        assertThatThrownBy(() -> orderService.requestOrderCancel(shippedOrder.getId(), customer.getId(), "Xin hủy lại"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("FEAT-T10: End-to-end order lifecycle polish (1-time edit address, confirm delivery + close pending cancel, reorder, 48h auto-approve, RETURN_REQUESTED sync & Customer Wallet)")
    void fullOrderLifecyclePolishAndCustomerWallet() throws Exception {
        User customer = userRepository.findByEmail("user@utecommerce.com").orElseThrow();
        User admin = userRepository.findByEmail("admin@utecommerce.com").orElseThrow();
        User shipper = userRepository.findByEmail("shipper@utecommerce.com")
                .orElseGet(() -> userRepository.save(User.builder()
                        .username("shipper_test2")
                        .email("shipper@utecommerce.com")
                        .password("$2a$10$dummyhashfortestonly1234567890123456789012345678901234")
                        .fullName("Shipper Test UTE")
                        .phone("0909888777")
                        .role(Role.ROLE_SHIPPER)
                        .active(true)
                        .emailVerified(true)
                        .build()));

        ProductVariant variant = productVariantRepository.findAll().stream()
                .filter(v -> Boolean.TRUE.equals(v.getActive()) && v.getStockQuantity() != null && v.getStockQuantity() >= 10)
                .findFirst()
                .orElseThrow();

        ShippingCarrier carrier = shippingCarrierRepository.findByActiveTrueOrderByBaseFeeAsc().stream()
                .findFirst()
                .orElseGet(() -> shippingCarrierRepository.save(ShippingCarrier.builder()
                        .name("GHTK Chuẩn")
                        .baseFee(new BigDecimal("22000"))
                        .estimatedDays(4)
                        .active(true)
                        .build()));

        // 1. Place order -> Edit shipping address 1 time while PENDING_CONFIRMATION (2nd edit blocked)
        cartService.addToCart(customer.getId(), variant.getId(), 1);
        Order order = orderService.placeOrder(customer.getId(), CheckoutRequest.builder()
                .recipientName("Ten Cu")
                .recipientPhone("0901111111")
                .shippingAddress("Dia chi cu, Thu Duc")
                .carrierId(carrier.getId())
                .paymentMethod(PaymentMethod.COD)
                .build()).get(0);

        mockMvc.perform(post("/orders/" + order.getOrderCode() + "/address")
                        .with(csrf())
                        .with(user("user@utecommerce.com").roles("USER"))
                        .param("recipientName", "Nguyen Van Moi")
                        .param("recipientPhone", "0909222333")
                        .param("shippingAddress", "1 Vo Van Ngan, Thu Duc, TP.HCM"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/orders/" + order.getOrderCode()));

        Order edited = orderService.getOrderById(order.getId());
        assertThat(edited.getRecipientName()).isEqualTo("Nguyen Van Moi");
        assertThat(edited.getRecipientPhone()).isEqualTo("0909222333");
        assertThat(edited.getAddressEdited()).isTrue();

        assertThatThrownBy(() -> orderService.updateShippingAddress(
                order.getId(), customer.getId(), "Lan 2", "0909333444", "Dia chi 2"))
                .isInstanceOf(BusinessException.class);

        // 2. Move to SHIPPED -> Customer submits cancel request (PENDING) -> Customer confirms delivery
        //    -> Order becomes DELIVERED and dangling PENDING cancel request automatically closes as REJECTED!
        orderService.updateOrderStatus(order.getId(), OrderStatus.CONFIRMED, admin.getId(), "Xác nhận");
        orderService.updateOrderStatus(order.getId(), OrderStatus.PROCESSING, admin.getId(), "Đóng gói");
        orderService.updateOrderStatus(order.getId(), OrderStatus.READY_FOR_PICKUP, admin.getId(), "Chờ lấy");
        orderService.assignShipper(order.getId(), shipper.getId(), admin.getId());
        orderService.updateOrderStatus(order.getId(), OrderStatus.PICKED_UP, shipper.getId(), "Đã lấy");
        orderService.updateOrderStatus(order.getId(), OrderStatus.SHIPPED, shipper.getId(), "Đang giao");
        orderService.requestOrderCancel(order.getId(), customer.getId(), "Đi vắng đột xuất");
        assertThat(orderService.getOrderById(order.getId()).getCancelRequestStatus())
                .isEqualTo(Order.CancelRequestStatus.PENDING);

        mockMvc.perform(post("/orders/" + order.getOrderCode() + "/confirm-delivery")
                        .with(csrf())
                        .with(user("user@utecommerce.com").roles("USER")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/orders/" + order.getOrderCode()));

        Order delivered = orderService.getOrderById(order.getId());
        assertThat(delivered.getStatus()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(delivered.getPaymentStatus()).isEqualTo("PAID");
        assertThat(delivered.getCancelRequestStatus()).isEqualTo(Order.CancelRequestStatus.REJECTED);

        // 3. RETURN_REQUESTED sync & revert on rejection
        orderService.markReturnRequested(order.getId(), customer.getId());
        assertThat(orderService.getOrderById(order.getId()).getStatus()).isEqualTo(OrderStatus.RETURN_REQUESTED);
        orderService.revertReturnRequested(order.getId(), admin.getId(), "Ảnh mờ");
        assertThat(orderService.getOrderById(order.getId()).getStatus()).isEqualTo(OrderStatus.DELIVERED);

        // 4. Re-order adds items back to cart cleanly
        mockMvc.perform(post("/orders/" + order.getOrderCode() + "/reorder")
                        .with(csrf())
                        .with(user("user@utecommerce.com").roles("USER")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/cart"));
        assertThat(cartService.countItems(customer.getId())).isGreaterThanOrEqualTo(1);

        // 5. 48-hour overdue pending cancel request is auto-approved by CancelRequestTimeoutScheduler
        Order overdueOrder = orderService.placeOrder(customer.getId(), CheckoutRequest.builder()
                .recipientName("Test 48h")
                .recipientPhone("0901234567")
                .shippingAddress("Thu Duc")
                .carrierId(carrier.getId())
                .paymentMethod(PaymentMethod.COD)
                .build()).get(0);
        orderService.updateOrderStatus(overdueOrder.getId(), OrderStatus.CONFIRMED, admin.getId(), "Xác nhận");
        orderService.updateOrderStatus(overdueOrder.getId(), OrderStatus.PROCESSING, admin.getId(), "Đóng gói");
        orderService.requestOrderCancel(overdueOrder.getId(), customer.getId(), "Shop chuẩn bị hàng quá lâu");
        jdbcTemplate.update("UPDATE orders SET cancel_requested_at = ? WHERE id = ?",
                Timestamp.valueOf(LocalDateTime.now().minusHours(50)), overdueOrder.getId());

        cancelRequestTimeoutScheduler.autoApproveExpiredCancelRequests();
        Order autoCancelled = orderService.getOrderById(overdueOrder.getId());
        assertThat(autoCancelled.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(autoCancelled.getCancelRequestStatus()).isEqualTo(Order.CancelRequestStatus.APPROVED);

        // 6. Customer Wallet page renders cleanly with balance & refund ledger
        mockMvc.perform(get("/account/wallet").with(user("user@utecommerce.com").roles("USER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ví UTECommerce")))
                .andExpect(content().string(containsString("Lịch sử biến động số dư")));
    }

    @Test
    @DisplayName("FEAT-T11: HS256 JWT API login/me, ROLE_MANAGER admin access, Profile password & address edit, and Vendor product edit")
    void jwtAuthManagerPermissionsProfileAndVendorEdit() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 6);
        User testUser = userRepository.save(User.builder()
                .username("jwtuser" + uid)
                .email("jwtuser-" + uid + "@test.com")
                .password(passwordEncoder.encode("oldPass123"))
                .fullName("JWT Test User")
                .phone("0901234567")
                .role(Role.ROLE_USER)
                .active(true)
                .emailVerified(true)
                .build());

        // 1. JWT Login & Bearer verification (/api/v1/auth/login & /api/v1/auth/me)
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized());

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + testUser.getEmail() + "\",\"password\":\"oldPass123\"}"))
                .andExpect(status().isOk())
                .andReturn();

        var loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String accessToken = loginJson.get("accessToken").asText();
        assertThat(accessToken.split("\\.")).hasSize(3);
        assertThat(loginJson.get("tokenType").asText()).isEqualTo("Bearer");
        assertThat(loginResult.getResponse().getCookie("UTE_JWT")).isNotNull();

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(testUser.getEmail())));

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + accessToken + "tampered"))
                .andExpect(status().isUnauthorized());

        // 2. Profile Change Password (UC_008) & login with new password via JWT
        mockMvc.perform(post("/profile/change-password")
                        .with(csrf())
                        .with(user(testUser.getEmail()).roles("USER"))
                        .param("currentPassword", "oldPass123")
                        .param("newPassword", "newPass456")
                        .param("confirmPassword", "newPass456"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/profile"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + testUser.getEmail() + "\",\"password\":\"newPass456\"}"))
                .andExpect(status().isOk());

        // 3. Profile Edit Address (UC_010)
        Address addr = addressRepository.save(Address.builder()
                .user(testUser)
                .recipientName("Cu")
                .phone("0901111111")
                .province("TP.HCM")
                .district("Thu Duc")
                .ward("Linh Chieu")
                .street("1 Vo Van Ngan")
                .isDefault(true)
                .build());

        mockMvc.perform(post("/profile/addresses/" + addr.getId() + "/edit")
                        .with(csrf())
                        .with(user(testUser.getEmail()).roles("USER"))
                        .param("recipientName", "Moi Cap Nhat")
                        .param("phone", "0909888777")
                        .param("province", "TP.HCM")
                        .param("district", "Quan 1")
                        .param("ward", "Ben Nghe")
                        .param("street", "99 Le Loi"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/profile"));

        Address updatedAddr = addressRepository.findById(addr.getId()).orElseThrow();
        assertThat(updatedAddr.getRecipientName()).isEqualTo("Moi Cap Nhat");
        assertThat(updatedAddr.getStreet()).isEqualTo("99 Le Loi");

        // 4. ROLE_MANAGER can access Admin Products, Brands, and Inventory without 403
        for (String managerPath : List.of("/admin/products", "/admin/brands", "/admin/inventory")) {
            mockMvc.perform(get(managerPath).with(user("manager-check@test.com").roles("MANAGER")))
                    .andExpect(status().isOk());
        }

        // 5. Vendor Edit Product (UC_021)
        Store store = vendorService.registerStore(testUser.getId(), StoreRegisterRequest.builder()
                .name("Shop Edit Test " + uid)
                .description("Test vendor product edit")
                .build());
        adminMarketplaceService.approveStore(store.getId(), null, "Duyệt mở shop test");

        Product created = vendorService.saveMyProduct(testUser.getId(), null, VendorProductRequest.builder()
                .name("Áo Sơ Mi Ban Đầu " + uid)
                .basePrice(new BigDecimal("250000"))
                .defaultSize("M")
                .defaultColor("Trắng")
                .initialStock(15)
                .build(), null);

        mockMvc.perform(get("/vendor/products").param("editId", String.valueOf(created.getId()))
                        .with(user(testUser.getEmail()).roles("VENDOR")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Chỉnh sửa sản phẩm Shop")));

        mockMvc.perform(post("/vendor/products")
                        .with(csrf())
                        .with(user(testUser.getEmail()).roles("VENDOR"))
                        .param("id", String.valueOf(created.getId()))
                        .param("name", "Áo Sơ Mi Đã Chỉnh Sửa " + uid)
                        .param("basePrice", "280000")
                        .param("defaultSize", "L")
                        .param("defaultColor", "Xanh Navy")
                        .param("initialStock", "30"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/vendor/products"));

        Product editedProduct = vendorService.getMyStoreProductById(testUser.getId(), created.getId());
        assertThat(editedProduct.getName()).isEqualTo("Áo Sơ Mi Đã Chỉnh Sửa " + uid);
        assertThat(editedProduct.getBasePrice()).isEqualByComparingTo("280000");
    }

    @Test
    @DisplayName("FEAT-T12: TiDBCompatibleMySQLDialect avoids FOR UPDATE OF <alias> and GET /cart/add redirects safely")
    void tidbDialectAndCartAddGetRedirect() throws Exception {
        TiDBCompatibleMySQLDialect dialect = new TiDBCompatibleMySQLDialect();
        assertThat(dialect.getForUpdateString("c1_0")).isEqualTo(" for update");
        assertThat(dialect.getLockingSupport().getMetadata().getWriteRowLockStrategy())
                .isEqualTo(org.hibernate.dialect.RowLockStrategy.NONE);

        mockMvc.perform(get("/cart/add").with(user("user@utecommerce.com").roles("USER")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/cart"));
    }

    @Test
    @DisplayName("FEAT-T13: Live password checklist renders on register/profile and backend enforces 8-20 chars + letters & digits")
    void livePasswordChecklistAndStrongPasswordPolicy() throws Exception {
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-pwd-checklist")))
                .andExpect(content().string(containsString("Từ 8 đến 20 ký tự")));

        mockMvc.perform(get("/js/main.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("initPasswordChecklists")));

        String uid = UUID.randomUUID().toString().substring(0, 8);
        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("username", "weak_" + uid)
                        .param("fullName", "Weak Password User")
                        .param("email", "weak-" + uid + "@test.com")
                        .param("phone", "0909111222")
                        .param("password", "onlyletters")
                        .param("confirmPassword", "onlyletters"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Mật khẩu phải từ 8")));

        assertThat(userRepository.findByEmail("weak-" + uid + "@test.com")).isEmpty();
    }

    @Test
    @DisplayName("FEAT-T14: Admin event-selected hero sale products render on homepage & color variants switch images")
    void adminEventProductsHeroAndColorVariantImages() throws Exception {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Product heroProd = Product.builder()
                .name("Sweat Half-Zip Event " + uid)
                .slug("sweat-half-zip-event-" + uid)
                .shortDescription("Form relaxed tối giản cho sự kiện năm mới")
                .basePrice(new BigDecimal("500000"))
                .originalPrice(new BigDecimal("650000"))
                .status(Product.ProductStatus.ACTIVE)
                .approved(true)
                .isFeatured(true)
                .soldCount(25)
                .build();
        heroProd.getVariants().add(ProductVariant.builder()
                .product(heroProd)
                .sku("EVT-PNK-" + uid)
                .size("M")
                .color("Hồng Pastel")
                .imageUrl("https://images.unsplash.com/photo-1556905055-8f358a7a47b2?w=800")
                .price(new BigDecimal("500000"))
                .stockQuantity(10)
                .active(true)
                .build());
        heroProd.getVariants().add(ProductVariant.builder()
                .product(heroProd)
                .sku("EVT-BLK-" + uid)
                .size("L")
                .color("Đen")
                .imageUrl("https://images.unsplash.com/photo-1556821840-3a63f95609a7?w=800")
                .price(new BigDecimal("500000"))
                .stockQuantity(10)
                .active(true)
                .build());
        heroProd.getImages().add(ProductImage.builder()
                .product(heroProd)
                .secureUrl("https://images.unsplash.com/photo-1556905055-8f358a7a47b2?w=800")
                .isPrimary(true)
                .sortOrder(1)
                .build());
        heroProd = productRepository.saveAndFlush(heroProd);

        com.utecommerce.dto.admin.PlatformPromotionRequest promoReq = com.utecommerce.dto.admin.PlatformPromotionRequest.builder()
                .code("NYEVT" + uid.toUpperCase())
                .title("NEW YEAR CELEBRATION")
                .discountType(com.utecommerce.entity.Promotion.DiscountType.PERCENTAGE)
                .percentValue(20)
                .minOrderAmount(BigDecimal.ZERO)
                .startsAt(LocalDateTime.now().minusHours(2))
                .endsAt(LocalDateTime.now().plusDays(7))
                .active(true)
                .featuredOnHome(true)
                .bannerSubtitle("NEW YEAR, NEW STYLES")
                .bannerTheme(com.utecommerce.entity.Promotion.BannerTheme.NEW_YEAR_BLUSH)
                .featuredProductIds(List.of(heroProd.getId()))
                .build();
        adminMarketplaceService.savePlatformPromotion(null, promoReq);

        // Homepage renders blush-pink cover + full-bleed product spotlight with 20% discounted event price (400.000 VND)
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("uq-theme-NEW_YEAR_BLUSH")))
                .andExpect(content().string(containsString("uq-hero-product-slide")))
                .andExpect(content().string(containsString(heroProd.getName())))
                .andExpect(content().string(containsString("400.000 VND")));

        // Product detail & catalog expose per-color image URLs for live color-to-image switching
        mockMvc.perform(get("/products/" + heroProd.getSlug()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-image=\"https://images.unsplash.com/photo-1556821840-3a63f95609a7?w=800\"")));

        mockMvc.perform(get("/products").param("keyword", heroProd.getName()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-swatch-image=\"https://images.unsplash.com/photo-1556821840-3a63f95609a7?w=800\"")));
    }

    @Test
    @DisplayName("FEAT-T15: Animated Collections, Interactive Store Locator filters & Click & Collect 0d checkout")
    void animatedCollectionsStoreLocatorAndClickCollectCheckout() throws Exception {
        // 1. Animated Collections & Styling pages render publicly
        mockMvc.perform(get("/collections"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-motion-banner")))
                .andExpect(content().string(containsString("STYLING")));

        mockMvc.perform(get("/collections/campus-lifewear-2027"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Campus LifeWear 2027")));

        // 2. Store Locator Map & Services filter + Click & Collect 0đ checkout
        String uid = UUID.randomUUID().toString().substring(0, 8);
        User owner = userRepository.save(User.builder()
                .username("cc_owner_" + uid)
                .fullName("Click Collect Owner")
                .email("cc-owner-" + uid + "@test.com")
                .password(passwordEncoder.encode("secret123"))
                .role(Role.ROLE_USER)
                .active(true)
                .emailVerified(true)
                .build());
        Store store = vendorService.registerStore(owner.getId(), StoreRegisterRequest.builder()
                .name("ClickCollect Flagship " + uid)
                .description("Shop test dịch vụ nhận hàng tại cửa hàng")
                .build());
        adminMarketplaceService.approveStore(store.getId(), null, "Duyệt shop Click & Collect");

        vendorService.updateMyStore(owner.getId(), StoreRegisterRequest.builder()
                .name(store.getName())
                .description(store.getDescription())
                .city("Đà Nẵng")
                .address("74 Bạch Đằng, Hải Châu, Đà Nẵng")
                .phone("0236 388 9922")
                .openingHours("08:30 – 21:30")
                .storeType(Store.StoreType.FLAGSHIP)
                .latitude(16.0678)
                .longitude(108.2244)
                .supportClickCollect(true)
                .hasParking(true)
                .supportAlteration(true)
                .supportInStoreExchange(true)
                .build(), true);

        mockMvc.perform(get("/stores")
                        .param("city", "Đà Nẵng")
                        .param("clickCollect", "true")
                        .param("hasParking", "true")
                        .param("alteration", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("uteStoreMap")))
                .andExpect(content().string(containsString(store.getName())));

        // Add product to cart and checkout with Click & Collect (0đ shipping)
        Product prod = vendorService.saveMyProduct(owner.getId(), null, VendorProductRequest.builder()
                .name("Áo ClickCollect " + uid)
                .basePrice(new BigDecimal("250000"))
                .defaultSize("M")
                .defaultColor("Đen")
                .initialStock(10)
                .build(), null);
        ProductVariant variant = productVariantRepository.findByProductIdAndActiveTrue(prod.getId()).get(0);

        User buyer = userRepository.save(User.builder()
                .username("cc_buyer_" + uid)
                .fullName("Buyer ClickCollect")
                .email("cc-buyer-" + uid + "@test.com")
                .password(passwordEncoder.encode("secret123"))
                .role(Role.ROLE_USER)
                .active(true)
                .emailVerified(true)
                .build());
        cartService.addToCart(buyer.getId(), variant.getId(), 1);

        List<Order> placed = orderService.placeOrder(buyer.getId(), CheckoutRequest.builder()
                .recipientName("Buyer ClickCollect")
                .recipientPhone("0912345678")
                .shippingAddress("Địa chỉ mặc định")
                .pickupAtStore(true)
                .paymentMethod(PaymentMethod.COD)
                .build());

        assertThat(placed).hasSize(1);
        Order order = placed.get(0);
        assertThat(order.getShippingFee()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(order.getShippingCarrier()).isNull();
        assertThat(order.getShippingAddress()).contains("[Nhận tại cửa hàng]").contains("74 Bạch Đằng");
    }
}
