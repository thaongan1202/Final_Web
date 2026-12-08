package com.utecommerce.m4;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.admin.CategoryFormRequest;
import com.utecommerce.dto.admin.CommissionRequest;
import com.utecommerce.dto.admin.PlatformPromotionRequest;
import com.utecommerce.dto.admin.ShippingCarrierRequest;
import com.utecommerce.dto.common.CloudinaryUploadResult;
import com.utecommerce.dto.returns.ReturnRequestResponse;
import com.utecommerce.dto.review.AdminReviewResponse;
import com.utecommerce.dto.review.CreateReviewRequest;
import com.utecommerce.dto.review.ProductReviewsResponse;
import com.utecommerce.entity.Category;
import com.utecommerce.entity.Commission;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderItem;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.entity.Promotion;
import com.utecommerce.entity.ReturnStatus;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.ShippingCarrier;
import com.utecommerce.entity.Store;
import com.utecommerce.entity.StoreStatus;
import com.utecommerce.entity.User;
import com.utecommerce.entity.WalletTransactionType;
import com.utecommerce.repository.CategoryRepository;
import com.utecommerce.repository.CommissionRepository;
import com.utecommerce.repository.NotificationRepository;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.ProductVariantRepository;
import com.utecommerce.repository.PromotionRepository;
import com.utecommerce.repository.ReturnRequestRepository;
import com.utecommerce.repository.ReviewRepository;
import com.utecommerce.repository.ShippingCarrierRepository;
import com.utecommerce.repository.StoreRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.repository.WalletTransactionRepository;
import com.utecommerce.service.AdminMarketplaceService;
import com.utecommerce.service.CloudinaryService;
import com.utecommerce.service.ReturnService;
import com.utecommerce.service.ReviewService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class MarketplaceUpgradeIntegrationTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private AdminMarketplaceService marketplaceService;
    @Autowired
    private ReviewService reviewService;
    @Autowired
    private ReturnService returnService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private StoreRepository storeRepository;
    @Autowired
    private CommissionRepository commissionRepository;
    @Autowired
    private ShippingCarrierRepository carrierRepository;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private PromotionRepository promotionRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductVariantRepository variantRepository;
    @Autowired
    private OrderRepository orderRepository;
    @Autowired
    private ReviewRepository reviewRepository;
    @Autowired
    private ReturnRequestRepository returnRequestRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private WalletTransactionRepository walletTransactionRepository;

    @MockitoBean
    private CloudinaryService cloudinaryService;

    private MockMvc mockMvc;
    private User admin;
    private User vendorOwner;
    private User otherVendor;
    private User customer;
    private Store store;
    private Product product;
    private ProductVariant variant;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        reviewRepository.deleteAll();
        returnRequestRepository.deleteAll();
        walletTransactionRepository.deleteAll();
        notificationRepository.deleteAll();
        orderRepository.deleteAll();

        admin = ensureUser("mkt-admin@test.com", "Admin MKT", Role.ROLE_ADMIN);
        vendorOwner = ensureUser("mkt-vendor@test.com", "Vendor MKT", Role.ROLE_VENDOR);
        otherVendor = ensureUser("mkt-other-vendor@test.com", "Other Vendor", Role.ROLE_VENDOR);
        customer = ensureUser("mkt-customer@test.com", "Customer MKT", Role.ROLE_USER);
        customer.setWalletBalance(BigDecimal.ZERO);
        customer = userRepository.save(customer);

        String uid = UUID.randomUUID().toString().substring(0, 8);
        store = storeRepository.save(Store.builder()
                .name("Shop MKT " + uid)
                .slug("shop-mkt-" + uid)
                .owner(vendorOwner)
                .status(StoreStatus.ACTIVE)
                .walletBalance(new BigDecimal("1000000"))
                .build());

        product = productRepository.save(Product.builder()
                .name("Áo Khoác MKT " + uid)
                .slug("ao-khoac-mkt-" + uid)
                .basePrice(new BigDecimal("450000"))
                .store(store)
                .approved(true)
                .status(Product.ProductStatus.ACTIVE)
                .build());

        variant = variantRepository.save(ProductVariant.builder()
                .product(product)
                .sku("MKT-SKU-" + uid)
                .size("M")
                .color("Đen")
                .price(new BigDecimal("450000"))
                .stockQuantity(30)
                .active(true)
                .build());

        when(cloudinaryService.uploadMediaAsset(any(), eq("utecommerce/reviews")))
                .thenReturn(new CloudinaryUploadResult("rev-vid",
                        "https://res.cloudinary.com/demo/video/upload/v1/review.mp4", "VIDEO"));
        when(cloudinaryService.uploadMediaAsset(any(), eq("utecommerce/returns")))
                .thenReturn(new CloudinaryUploadResult("ret-img",
                        "https://res.cloudinary.com/demo/image/upload/v1/return.jpg", "IMAGE"));
    }

    @Test
    @DisplayName("MKT-T01: Review with video syncs Product & Store ratingAvg and supports owner Vendor reply")
    void reviewVideoSyncsRatingsAndVendorReply() {
        Order order = createDeliveredOrder(customer, new BigDecimal("450000"));
        CreateReviewRequest req = CreateReviewRequest.builder()
                .orderId(order.getId())
                .rating(5)
                .materialRating(5)
                .fitRating(5)
                .colorRating(5)
                .comment("Áo khoác chất dày dặn, đường may rất chắc chắn, video quay thực tế đẹp lắm!")
                .build();

        MockMultipartFile video = new MockMultipartFile(
                "images", "unbox.mp4", "video/mp4", "fake-video-bytes".getBytes());

        ProductReviewsResponse created = reviewService.createProductReview(
                product.getId(), customer.getId(), req, List.of(video));
        assertThat(created.getReviews()).hasSize(1);
        assertThat(created.getReviews().get(0).getImageUrls())
                .containsExactly("https://res.cloudinary.com/demo/video/upload/v1/review.mp4");

        Product refreshedProduct = productRepository.findById(product.getId()).orElseThrow();
        Store refreshedStore = storeRepository.findById(store.getId()).orElseThrow();
        assertThat(refreshedProduct.getRatingAvg()).isEqualTo(5.0);
        assertThat(refreshedStore.getRatingAvg()).isEqualTo(5.0);

        Long reviewId = created.getReviews().get(0).getId();

        // Other vendor cannot reply
        assertThatThrownBy(() -> reviewService.replyToReview(
                reviewId, otherVendor.getId(), false, "Cảm ơn bạn"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);

        // Store owner can reply
        AdminReviewResponse replied = reviewService.replyToReview(
                reviewId, vendorOwner.getId(), false, "Shop cảm ơn bạn đã tin tưởng ủng hộ!");
        assertThat(replied.getVendorReply()).isEqualTo("Shop cảm ơn bạn đã tin tưởng ủng hộ!");
        assertThat(replied.getVendorRepliedAt()).isNotNull();
    }

    @Test
    @DisplayName("MKT-T02: Approving ReturnRequest credits User walletBalance and logs WalletTransaction")
    void returnApprovalCreditsUserWallet() {
        Order order = createDeliveredOrder(customer, new BigDecimal("450000"));
        MockMultipartFile evidencePhoto = new MockMultipartFile(
                "evidences", "defect.jpg", "image/jpeg", "fake-evidence-bytes".getBytes());
        ReturnRequestResponse created = returnService.createReturn(
                customer.getId(),
                order.getId(),
                "Sản phẩm bị lỗi đường chỉ phần vai áo, mong shop hỗ trợ hoàn tiền.",
                List.of(evidencePhoto));

        ReturnRequestResponse approved = returnService.approve(
                created.getId(), admin.getId(), "Đã xác minh lỗi sản phẩm và hoàn tiền vào ví.");
        assertThat(approved.getStatus()).isEqualTo(ReturnStatus.APPROVED);

        User updatedCustomer = userRepository.findById(customer.getId()).orElseThrow();
        assertThat(updatedCustomer.getWalletBalance()).isEqualByComparingTo("450000.00");

        var txs = walletTransactionRepository.findByUserIdOrderByCreatedAtDesc(customer.getId());
        assertThat(txs).isNotEmpty();
        assertThat(txs.get(0).getType()).isEqualTo(WalletTransactionType.RETURN_REFUND);
        assertThat(txs.get(0).getAmount()).isEqualByComparingTo("450000.00");
    }

    @Test
    @DisplayName("MKT-T03: AdminMarketplaceService CRUD & Store approval upgrades ROLE_USER -> ROLE_VENDOR")
    void marketplaceAdminCrudAndStoreApproval() {
        String uid = UUID.randomUUID().toString().substring(0, 6);

        Commission comm = marketplaceService.saveCommission(null, CommissionRequest.builder()
                .name("Gói Test " + uid)
                .ratePercent(new BigDecimal("6.50"))
                .description("Chiết khấu thử nghiệm")
                .active(true)
                .build());
        assertThat(comm.getId()).isNotNull();

        User applicant = ensureUser("applicant-" + uid + "@test.com", "Chủ Shop Mới", Role.ROLE_USER);
        Store pendingStore = storeRepository.save(Store.builder()
                .name("Shop Chờ Duyệt " + uid)
                .slug("shop-cho-duyet-" + uid)
                .owner(applicant)
                .status(StoreStatus.PENDING)
                .build());

        Store approvedStore = marketplaceService.approveStore(pendingStore.getId(), comm.getId(), "Hồ sơ hợp lệ");
        assertThat(approvedStore.getStatus()).isEqualTo(StoreStatus.ACTIVE);
        assertThat(approvedStore.getCommission().getId()).isEqualTo(comm.getId());

        User upgradedOwner = userRepository.findById(applicant.getId()).orElseThrow();
        assertThat(upgradedOwner.getRole()).isEqualTo(Role.ROLE_VENDOR);

        ShippingCarrier carrier = marketplaceService.saveCarrier(null, ShippingCarrierRequest.builder()
                .name("Ship Express " + uid)
                .baseFee(new BigDecimal("22000"))
                .estimatedDays(2)
                .active(true)
                .build());
        assertThat(carrier.getId()).isNotNull();

        Category cat = marketplaceService.saveCategory(null, CategoryFormRequest.builder()
                .name("Áo Len Test " + uid)
                .active(true)
                .build());
        assertThat(cat.getSlug()).startsWith("ao-len-test");

        Promotion freeship = marketplaceService.savePlatformPromotion(null, PlatformPromotionRequest.builder()
                .code("SHIP" + uid.toUpperCase())
                .title("Freeship Test")
                .discountType(Promotion.DiscountType.SHIPPING_DISCOUNT)
                .fixedAmount(new BigDecimal("20000"))
                .minOrderAmount(new BigDecimal("100000"))
                .startsAt(LocalDateTime.now().minusHours(1))
                .endsAt(LocalDateTime.now().plusDays(5))
                .active(true)
                .build());
        assertThat(freeship.getScope()).isEqualTo(Promotion.PromotionScope.PLATFORM);
        assertThat(freeship.getDiscountType()).isEqualTo(Promotion.DiscountType.SHIPPING_DISCOUNT);

        Product locked = marketplaceService.updateProductApproval(product.getId(), false);
        assertThat(locked.getApproved()).isFalse();
    }

    @Test
    @WithMockUser(username = "manager@test.com", roles = "MANAGER")
    @DisplayName("MKT-T04: ROLE_MANAGER can render all 7 Admin CRUD pages but cannot change user roles (ROLE_ADMIN only)")
    void managerAccessAndRoleRestriction() throws Exception {
        for (String path : List.of(
                "/admin/users",
                "/admin/stores",
                "/admin/products",
                "/admin/categories",
                "/admin/commissions",
                "/admin/carriers",
                "/admin/promotions")) {
            mockMvc.perform(get(path)).andExpect(status().isOk());
        }

        mockMvc.perform(post("/admin/users/" + customer.getId() + "/role")
                        .with(csrf())
                        .param("role", "ROLE_ADMIN"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "vendor@test.com", roles = "VENDOR")
    @DisplayName("MKT-T05: ROLE_VENDOR is forbidden from /admin/** pages")
    void vendorForbiddenFromAdminPages() throws Exception {
        mockMvc.perform(get("/admin/stores")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/users")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "shipper@test.com", roles = "SHIPPER")
    @DisplayName("MKT-T06: ROLE_SHIPPER is forbidden from /admin/** pages")
    void shipperForbiddenFromAdminPages() throws Exception {
        mockMvc.perform(get("/admin/carriers")).andExpect(status().isForbidden());
    }

    private User ensureUser(String email, String fullName, Role role) {
        return userRepository.findByEmail(email).orElseGet(() -> userRepository.save(User.builder()
                .email(email)
                .password("encoded-pass")
                .fullName(fullName)
                .phone("0901234567")
                .role(role)
                .active(true)
                .emailVerified(true)
                .build()));
    }

    private Order createDeliveredOrder(User buyer, BigDecimal total) {
        Order order = Order.builder()
                .orderCode("ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .user(buyer)
                .store(store)
                .status(OrderStatus.DELIVERED)
                .subtotal(total)
                .totalAmount(total)
                .recipientName(buyer.getFullName())
                .recipientPhone("0901234567")
                .shippingAddress("01 Võ Văn Ngân, Thủ Đức")
                .build();
        order.getItems().add(OrderItem.builder()
                .order(order)
                .variant(variant)
                .skuSnapshot(variant.getSku())
                .productNameSnapshot(product.getName())
                .sizeSnapshot(variant.getSize())
                .colorSnapshot(variant.getColor())
                .quantity(1)
                .unitPrice(total)
                .lineTotal(total)
                .build());
        return orderRepository.saveAndFlush(order);
    }
}
