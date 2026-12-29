package com.utecommerce.m4;

import com.utecommerce.dto.admin.PlatformPromotionRequest;
import com.utecommerce.dto.auth.RegisterRequest;
import com.utecommerce.dto.vendor.StoreRegisterRequest;
import com.utecommerce.dto.vendor.VendorProductRequest;
import com.utecommerce.dto.vendor.VendorRevenueSummaryDTO;
import com.utecommerce.entity.OtpToken;
import com.utecommerce.entity.OtpType;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.Promotion;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.Store;
import com.utecommerce.entity.StoreStatus;
import com.utecommerce.entity.User;
import com.utecommerce.repository.OtpTokenRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.AccountIdentityService;
import com.utecommerce.service.AdminMarketplaceService;
import com.utecommerce.service.CustomerEngagementService;
import com.utecommerce.service.UserService;
import com.utecommerce.service.VendorService;
import com.utecommerce.service.impl.UnverifiedAccountScheduler;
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
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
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
                .andExpect(content().string(containsString("selectedVariantId")));
    }
}
