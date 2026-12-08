package com.utecommerce.m4;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.common.CloudinaryUploadResult;
import com.utecommerce.dto.review.CreateReviewRequest;
import com.utecommerce.dto.review.ProductReviewsResponse;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderItem;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.entity.ReviewStatus;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.User;
import com.utecommerce.repository.NotificationRepository;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.ProductVariantRepository;
import com.utecommerce.repository.ReviewRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.CloudinaryService;
import com.utecommerce.service.ReviewService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class ReviewServiceIntegrationTest {

    @Autowired
    private ReviewService reviewService;
    @Autowired
    private ReviewRepository reviewRepository;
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

    @MockitoBean
    private CloudinaryService cloudinaryService;

    private User customerA;
    private User customerB;
    private Product product;
    private ProductVariant variant;

    @BeforeEach
    void setUp() throws Exception {
        reviewRepository.deleteAll();
        notificationRepository.deleteAll();
        orderRepository.deleteAll();

        customerA = ensureUser("review-a@test.com", "Khách Hàng A");
        customerB = ensureUser("review-b@test.com", "Khách Hàng B");

        String uid = UUID.randomUUID().toString().substring(0, 8);
        product = productRepository.save(Product.builder()
                .name("Áo Polo UTE Test " + uid)
                .slug("ao-polo-ute-test-" + uid)
                .basePrice(new BigDecimal("250000"))
                .status(Product.ProductStatus.ACTIVE)
                .build());
        variant = variantRepository.save(ProductVariant.builder()
                .product(product)
                .sku("POLO-TEST-" + uid)
                .size("L")
                .color("Xanh Navy")
                .price(new BigDecimal("250000"))
                .stockQuantity(20)
                .active(true)
                .build());

        when(cloudinaryService.uploadMediaAsset(any(), eq("utecommerce/reviews")))
                .thenReturn(new CloudinaryUploadResult("rev1",
                        "https://res.cloudinary.com/demo/image/upload/v1/review-sample.jpg", "IMAGE"));
    }

    @Test
    @DisplayName("M4-T01: Customer reviews a DELIVERED order item with sub-ratings and image")
    void reviewDeliveredItemSucceeds() {
        Order deliveredOrder = createOrder(customerA, OrderStatus.DELIVERED);

        CreateReviewRequest request = CreateReviewRequest.builder()
                .orderId(deliveredOrder.getId())
                .rating(5)
                .materialRating(5)
                .fitRating(4)
                .colorRating(5)
                .comment("Chất vải cotton dày dặn, form chuẩn đẹp, đường may tỉ mỉ và giao hàng rất nhanh!")
                .build();
        MockMultipartFile photo = new MockMultipartFile(
                "images", "shirt.jpg", "image/jpeg", "fake-image-bytes".getBytes());

        ProductReviewsResponse response = reviewService.createProductReview(
                product.getId(), customerA.getId(), request, List.of(photo));

        assertThat(response.getTotalReviews()).isEqualTo(1);
        assertThat(response.getAverageRating()).isEqualTo(5.0);
        assertThat(response.isCanReview()).isFalse();
        assertThat(response.getReviews()).hasSize(1);
        assertThat(response.getReviews().get(0).getProductColor()).isEqualTo("Xanh Navy");
        assertThat(response.getReviews().get(0).getProductSize()).isEqualTo("L");
        assertThat(response.getReviews().get(0).getImageUrls())
                .containsExactly("https://res.cloudinary.com/demo/image/upload/v1/review-sample.jpg");
    }

    @Test
    @DisplayName("M4-T02 / T-REV-01: Reviewing PENDING order or another user's DELIVERED order is rejected")
    void reviewPendingOrOtherUsersOrderRejected() {
        Order pendingOrder = createOrder(customerA, OrderStatus.PENDING_CONFIRMATION);
        Order customerBDelivered = createOrder(customerB, OrderStatus.DELIVERED);

        CreateReviewRequest pendingReq = CreateReviewRequest.builder()
                .orderId(pendingOrder.getId())
                .rating(4)
                .comment("Chưa giao hàng mà thử đánh giá sản phẩm cho đủ năm mươi ký tự hợp lệ nhé!")
                .build();

        assertThatThrownBy(() -> reviewService.createProductReview(
                product.getId(), customerA.getId(), pendingReq, List.of()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        CreateReviewRequest otherUserReq = CreateReviewRequest.builder()
                .orderId(customerBDelivered.getId())
                .rating(5)
                .comment("Thử đánh giá đơn hàng của người khác với nội dung đủ dài trên năm mươi ký tự!")
                .build();

        assertThatThrownBy(() -> reviewService.createProductReview(
                product.getId(), customerA.getId(), otherUserReq, List.of()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("M4-T03: Duplicate review for the same order and product is blocked")
    void duplicateReviewBlocked() {
        Order deliveredOrder = createOrder(customerA, OrderStatus.DELIVERED);
        CreateReviewRequest req = CreateReviewRequest.builder()
                .orderId(deliveredOrder.getId())
                .rating(5)
                .comment("Đánh giá lần đầu rất tốt, chất liệu thoáng mát, đóng gói cẩn thận và giao đúng hẹn!")
                .build();

        reviewService.createProductReview(product.getId(), customerA.getId(), req, List.of());

        assertThatThrownBy(() -> reviewService.createProductReview(
                product.getId(), customerA.getId(), req, List.of()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("M4-T04: Admin moderation hides/shows review and updates public visibility")
    void adminModerationChangesVisibility() {
        Order deliveredOrder = createOrder(customerA, OrderStatus.DELIVERED);
        CreateReviewRequest req = CreateReviewRequest.builder()
                .orderId(deliveredOrder.getId())
                .rating(4)
                .comment("Sản phẩm đẹp, giao nhanh, mặc rất thoải mái và đúng màu sắc như hình mô tả của shop!")
                .build();
        ProductReviewsResponse created = reviewService.createProductReview(
                product.getId(), customerA.getId(), req, List.of());
        Long reviewId = created.getReviews().get(0).getId();

        // Hide review
        reviewService.updateReviewStatus(reviewId, ReviewStatus.HIDDEN);
        ProductReviewsResponse afterHide = reviewService.getProductReviews(product.getId(), customerA.getId());
        assertThat(afterHide.getTotalReviews()).isZero();
        assertThat(afterHide.getReviews()).isEmpty();
        assertThat(afterHide.getAverageRating()).isEqualTo(0.0);

        // Restore visibility
        reviewService.updateReviewStatus(reviewId, ReviewStatus.VISIBLE);
        ProductReviewsResponse afterShow = reviewService.getProductReviews(product.getId(), customerA.getId());
        assertThat(afterShow.getTotalReviews()).isEqualTo(1);
        assertThat(afterShow.getAverageRating()).isEqualTo(4.0);
    }

    @Test
    @DisplayName("M4-T05: Review comment shorter than 50 characters is rejected")
    void shortReviewCommentRejected() {
        Order deliveredOrder = createOrder(customerA, OrderStatus.DELIVERED);
        CreateReviewRequest shortReq = CreateReviewRequest.builder()
                .orderId(deliveredOrder.getId())
                .rating(5)
                .comment("Quá ngắn")
                .build();

        assertThatThrownBy(() -> reviewService.createProductReview(
                product.getId(), customerA.getId(), shortReq, List.of()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    private User ensureUser(String email, String fullName) {
        return userRepository.findByEmail(email).orElseGet(() -> userRepository.save(User.builder()
                .email(email)
                .password("encoded-pass")
                .fullName(fullName)
                .phone("0900000001")
                .role(Role.ROLE_USER)
                .active(true)
                .build()));
    }

    private Order createOrder(User user, OrderStatus status) {
        Order order = Order.builder()
                .orderCode("ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .user(user)
                .status(status)
                .subtotal(new BigDecimal("250000"))
                .totalAmount(new BigDecimal("250000"))
                .recipientName(user.getFullName())
                .recipientPhone("0900000001")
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
