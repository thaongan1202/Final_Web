package com.utecommerce.m4;

import com.sun.net.httpserver.HttpServer;
import com.utecommerce.dto.review.AdminReviewResponse;
import com.utecommerce.dto.review.CreateReviewRequest;
import com.utecommerce.dto.review.ProductReviewsResponse;
import com.utecommerce.dto.review.SentimentAnalysisResult;
import com.utecommerce.dto.review.SentimentSummaryDTO;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderItem;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.entity.Review;
import com.utecommerce.entity.ReviewStatus;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.SentimentLabel;
import com.utecommerce.entity.User;
import com.utecommerce.repository.NotificationRepository;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.ProductVariantRepository;
import com.utecommerce.repository.ReturnRequestRepository;
import com.utecommerce.repository.ReviewRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.repository.WalletTransactionRepository;
import com.utecommerce.service.ReviewService;
import com.utecommerce.service.impl.SentimentAnalysisServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
class SentimentAnalysisIntegrationTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private ReviewService reviewService;
    @Autowired
    private ReviewRepository reviewRepository;
    @Autowired
    private ReturnRequestRepository returnRequestRepository;
    @Autowired
    private WalletTransactionRepository walletTransactionRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private OrderRepository orderRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductVariantRepository variantRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ObjectMapper objectMapper;

    private MockMvc mockMvc;
    private User customer;
    private Product product;
    private ProductVariant variant;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();

        reviewRepository.deleteAll();
        returnRequestRepository.deleteAll();
        walletTransactionRepository.deleteAll();
        notificationRepository.deleteAll();
        orderRepository.deleteAll();

        customer = userRepository.findByEmail("sent-user@test.com")
                .orElseGet(() -> userRepository.save(User.builder()
                        .email("sent-user@test.com")
                        .password("encoded-pass")
                        .fullName("Khách Sentiment")
                        .phone("0901112223")
                        .role(Role.ROLE_USER)
                        .active(true)
                        .emailVerified(true)
                        .build()));

        String uid = UUID.randomUUID().toString().substring(0, 8);
        product = productRepository.save(Product.builder()
                .name("Áo Sơ Mi Sentiment " + uid)
                .slug("ao-so-mi-sentiment-" + uid)
                .basePrice(new BigDecimal("320000"))
                .status(Product.ProductStatus.ACTIVE)
                .approved(true)
                .build());

        variant = variantRepository.save(ProductVariant.builder()
                .product(product)
                .sku("SENT-" + uid)
                .size("L")
                .color("Trắng")
                .price(new BigDecimal("320000"))
                .stockQuantity(15)
                .active(true)
                .build());
    }

    @Test
    @DisplayName("SENT-T01: Local bilingual NLP classifies Vietnamese/English positive, negative, mixed and RATING_CONFLICT")
    void localBilingualSentimentClassification() {
        SentimentAnalysisServiceImpl local = new SentimentAnalysisServiceImpl(
                objectMapper, false, "", "", 3000, 0.55, false);

        SentimentAnalysisResult pos = local.analyze(
                "Chất vải cotton mềm mát, form chuẩn đẹp, đường may tỉ mỉ và giao hàng nhanh rất hài lòng!",
                5, 1L, "Áo Polo");
        assertThat(pos.getLabel()).isEqualTo(SentimentLabel.POSITIVE);
        assertThat(pos.getSource()).isEqualTo(SentimentAnalysisServiceImpl.SOURCE_LOCAL_FALLBACK);
        assertThat(pos.getKeyPhrases()).isNotEmpty();

        SentimentAnalysisResult negConflict = local.analyze(
                "Áo bị rách, chất lượng kém, đường chỉ lỗi và giao hàng chậm quá thất vọng phí tiền!",
                5, 1L, "Áo Polo");
        assertThat(negConflict.getLabel()).isEqualTo(SentimentLabel.NEGATIVE);
        assertThat(negConflict.isNeedsReview()).isTrue();
        assertThat(negConflict.getReviewReasons()).contains("RATING_CONFLICT");

        SentimentAnalysisResult mixed = local.analyze(
                "Great quality fabric and comfortable fit, but delivery was terribly slow and disappointing.",
                3, 1L, "Polo Shirt");
        assertThat(mixed.getLabel()).isEqualTo(SentimentLabel.MIXED);
        assertThat(mixed.isNeedsReview()).isTrue();
        assertThat(mixed.getReviewReasons()).contains("MIXED_SENTIMENT");
    }

    @Test
    @DisplayName("SENT-T02: Integrates with AWS Cloud Sentiment API (POST /reviews) and falls back cleanly on HTTP 502")
    void cloudApiContractAndFallback() throws Exception {
        AtomicReference<String> receivedAuth = new AtomicReference<>();
        AtomicReference<String> receivedBody = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        int port = server.getAddress().getPort();

        server.createContext("/dev/reviews", exchange -> {
            receivedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            receivedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String responseJson = """
                    {
                      "reviewId": "cloud-uuid-1234",
                      "status": "DONE",
                      "sentiment": "POSITIVE",
                      "scores": { "positive": 0.84, "negative": 0.02, "neutral": 0.14, "mixed": 0.0 },
                      "keyPhrases": [
                        { "text": "works super fast", "score": 0.85 },
                        { "text": "great fabric", "score": 0.79 }
                      ],
                      "needsReview": false,
                      "reviewReasons": [],
                      "reviewDate": "2026-12-21"
                    }
                    """;
            byte[] bytes = responseJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(201, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        try {
            SentimentAnalysisServiceImpl cloudClient = new SentimentAnalysisServiceImpl(
                    objectMapper,
                    true,
                    "http://localhost:" + port + "/dev",
                    "test-cognito-jwt",
                    3000,
                    0.55,
                    false
            );
            assertThat(cloudClient.isCloudConfigured()).isTrue();

            SentimentAnalysisResult res = cloudClient.analyze(
                    "Excellent shirt, great fabric and works super fast for delivery!",
                    5, product.getId(), product.getName());

            assertThat(receivedAuth.get()).isEqualTo("Bearer test-cognito-jwt");
            assertThat(receivedBody.get()).contains("Excellent shirt");
            assertThat(res.getSource()).isEqualTo(SentimentAnalysisServiceImpl.SOURCE_CLOUD_API);
            assertThat(res.getCloudReviewId()).isEqualTo("cloud-uuid-1234");
            assertThat(res.getLabel()).isEqualTo(SentimentLabel.POSITIVE);
            assertThat(res.getKeyPhrases()).containsExactly("works super fast", "great fabric");
            assertThat(res.isNeedsReview()).isFalse();

            // Simulate Cloud API outage (502)
            server.removeContext("/dev/reviews");
            server.createContext("/dev/reviews", exchange -> {
                byte[] err = "{\"error\":\"ANALYSIS_FAILED\"}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(502, err.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(err);
                }
            });

            SentimentAnalysisResult fallback = cloudClient.analyze(
                    "Terrible product, completely broken and poor quality waste of money!",
                    1, product.getId(), product.getName());
            assertThat(fallback.getSource()).isEqualTo(SentimentAnalysisServiceImpl.SOURCE_LOCAL_FALLBACK);
            assertThat(fallback.getLabel()).isEqualTo(SentimentLabel.NEGATIVE);
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("SENT-T03: ReviewService auto-analyzes new reviews, backfills pending reviews and filters by sentiment")
    void reviewServiceAutoAnalysisAndBackfill() {
        Order order1 = createDeliveredOrder(customer);
        CreateReviewRequest req = CreateReviewRequest.builder()
                .orderId(order1.getId())
                .rating(5)
                .comment("Sản phẩm bị rách đường may, vải nóng, giao hàng chậm quá thất vọng và phí tiền!")
                .build();

        ProductReviewsResponse created = reviewService.createProductReview(
                product.getId(), customer.getId(), req, List.of());
        assertThat(created.getReviews()).hasSize(1);
        assertThat(created.getReviews().get(0).getSentimentLabel()).isEqualTo(SentimentLabel.NEGATIVE);
        assertThat(created.getReviews().get(0).getSentimentNeedsReview()).isTrue();
        assertThat(created.getReviews().get(0).getSentimentReasons()).contains("RATING_CONFLICT");

        // Legacy review without sentiment
        Order order2 = createDeliveredOrder(customer);
        Review legacy = reviewRepository.saveAndFlush(Review.builder()
                .user(customer)
                .product(product)
                .order(order2)
                .rating(5)
                .comment("Áo rất đẹp, vải mềm thoáng mát, form chuẩn đẹp và giao hàng nhanh rất ưng ý!")
                .status(ReviewStatus.VISIBLE)
                .build());
        assertThat(legacy.getSentimentLabel()).isNull();

        SentimentSummaryDTO before = reviewService.getSentimentSummary();
        assertThat(before.getPendingAnalysis()).isEqualTo(1);

        int backfilled = reviewService.analyzePendingReviews();
        assertThat(backfilled).isEqualTo(1);

        Page<AdminReviewResponse> negFlagged = reviewService.getAdminReviews(
                0, 10, null, null, null, SentimentLabel.NEGATIVE, true);
        assertThat(negFlagged.getTotalElements()).isEqualTo(1);

        SentimentSummaryDTO after = reviewService.getSentimentSummary();
        assertThat(after.getTotalAnalyzed()).isEqualTo(2);
        assertThat(after.getPendingAnalysis()).isZero();
        assertThat(after.getPositiveCount()).isEqualTo(1);
        assertThat(after.getNegativeCount()).isEqualTo(1);
    }

    @Test
    @WithMockUser(username = "manager@test.com", roles = "MANAGER")
    @DisplayName("SENT-T04: Admin reviews filter and Dashboard render 200 OK with sentiment data")
    void adminViewsRenderSentimentWidgets() throws Exception {
        mockMvc.perform(get("/admin/reviews").param("sentiment", "NEGATIVE").param("needsReview", "true"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/admin/dashboard"))
                .andExpect(status().isOk());
    }

    private Order createDeliveredOrder(User buyer) {
        Order order = Order.builder()
                .orderCode("ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .user(buyer)
                .status(OrderStatus.DELIVERED)
                .subtotal(new BigDecimal("320000"))
                .totalAmount(new BigDecimal("320000"))
                .recipientName(buyer.getFullName())
                .recipientPhone("0901112223")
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
                .unitPrice(variant.getPrice())
                .lineTotal(variant.getPrice())
                .build());
        return orderRepository.saveAndFlush(order);
    }
}
