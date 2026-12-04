package com.utecommerce.service.impl;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.review.AdminReviewResponse;
import com.utecommerce.dto.review.CreateReviewRequest;
import com.utecommerce.dto.review.ProductReviewsResponse;
import com.utecommerce.dto.review.ReviewOrderOption;
import com.utecommerce.dto.review.ReviewResponse;
import com.utecommerce.dto.review.ReviewedProductOption;
import com.utecommerce.entity.NotificationType;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderItem;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductImage;
import com.utecommerce.entity.Review;
import com.utecommerce.entity.ReviewStatus;
import com.utecommerce.entity.User;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.ReviewRepository;
import com.utecommerce.repository.ReviewedProductProjection;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.CloudinaryService;
import com.utecommerce.service.NotificationService;
import com.utecommerce.service.ReviewService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReviewServiceImpl implements ReviewService {

    private static final int MAX_REVIEW_IMAGES = 5;
    private static final long MAX_IMAGE_BYTES = 5L * 1024 * 1024;

    private final ReviewRepository reviewRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final CloudinaryService cloudinaryService;
    private final NotificationService notificationService;

    @Override
    @Transactional(readOnly = true)
    public ProductReviewsResponse getProductReviews(Long productId, Long currentUserId) {
        getExistingProduct(productId);

        List<Review> visibleReviews = reviewRepository
                .findByProductIdAndStatusOrderByCreatedAtDesc(productId, ReviewStatus.VISIBLE);
        List<ReviewResponse> reviewResponses = visibleReviews.stream()
                .map(this::toReviewResponse)
                .toList();

        Double avgRaw = reviewRepository.calculateAverageRatingByProductIdAndStatus(productId, ReviewStatus.VISIBLE);
        double averageRating = avgRaw == null ? 0.0 : Math.round(avgRaw * 10.0) / 10.0;
        int totalReviews = (int) reviewRepository.countByProductIdAndStatus(productId, ReviewStatus.VISIBLE);

        Map<Integer, Long> ratingBreakdown = new LinkedHashMap<>();
        for (int star = 5; star >= 1; star--) {
            ratingBreakdown.put(star, 0L);
        }
        for (Object[] row : reviewRepository.countRatingBreakdownByProductIdAndStatus(productId, ReviewStatus.VISIBLE)) {
            Integer star = ((Number) row[0]).intValue();
            Long count = ((Number) row[1]).longValue();
            ratingBreakdown.put(star, count);
        }

        List<Order> deliveredOrders = currentUserId == null
                ? List.of()
                : reviewRepository.findDeliveredOrdersWithProduct(currentUserId, productId, OrderStatus.DELIVERED);
        List<Long> deliveredOrderIds = deliveredOrders.stream().map(Order::getId).toList();
        List<Long> reviewedOrderIds = deliveredOrderIds.isEmpty()
                ? List.of()
                : reviewRepository.findReviewedOrderIds(currentUserId, productId, deliveredOrderIds);
        Set<Long> reviewedOrderIdSet = new HashSet<>(reviewedOrderIds);

        List<ReviewOrderOption> eligibleOrders = deliveredOrders.stream()
                .filter(order -> !reviewedOrderIdSet.contains(order.getId()))
                .map(order -> toReviewOrderOption(order, productId))
                .toList();

        String eligibilityMessage;
        if (currentUserId == null) {
            eligibilityMessage = "Vui lòng đăng nhập để kiểm tra quyền đánh giá sản phẩm này.";
        } else if (eligibleOrders.isEmpty()) {
            eligibilityMessage = "Bạn chỉ có thể đánh giá sản phẩm thuộc đơn hàng đã giao thành công (DELIVERED) và chưa từng đánh giá.";
        } else {
            eligibilityMessage = "Chọn đơn hàng đã nhận để gửi đánh giá sản phẩm.";
        }

        return ProductReviewsResponse.builder()
                .reviews(reviewResponses)
                .averageRating(averageRating)
                .totalReviews(totalReviews)
                .ratingBreakdown(ratingBreakdown)
                .canReview(!eligibleOrders.isEmpty())
                .eligibleOrders(eligibleOrders)
                .reviewedOrderIds(reviewedOrderIds)
                .eligibilityMessage(eligibilityMessage)
                .build();
    }

    @Override
    @Transactional
    public ProductReviewsResponse createProductReview(
            Long productId,
            Long userId,
            CreateReviewRequest request,
            List<MultipartFile> images) {
        if (userId == null) {
            throw BusinessException.forbidden("Vui lòng đăng nhập để đánh giá sản phẩm.");
        }

        Product product = getExistingProduct(productId);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy tài khoản người dùng."));

        boolean deliveredPurchase = reviewRepository.existsDeliveredPurchase(
                request.getOrderId(), userId, productId, OrderStatus.DELIVERED);
        if (!deliveredPurchase) {
            throw BusinessException.badRequest(
                    "Chỉ có thể đánh giá sản phẩm trong đơn hàng của chính bạn đã giao thành công (DELIVERED).");
        }

        if (reviewRepository.existsByUserIdAndProductIdAndOrderId(userId, productId, request.getOrderId())) {
            throw BusinessException.conflict("Bạn đã đánh giá sản phẩm này cho đơn hàng đã chọn.");
        }

        Order order = orderRepository.findById(request.getOrderId())
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy đơn hàng."));

        OrderItem purchasedItem = order.getItems().stream()
                .filter(item -> item.getVariant() != null
                        && item.getVariant().getProduct() != null
                        && item.getVariant().getProduct().getId().equals(productId))
                .findFirst()
                .orElseThrow(() -> BusinessException.badRequest("Đơn hàng không chứa sản phẩm này."));

        List<String> uploadedUrls = uploadReviewImages(images);

        int rating = request.getRating();
        Review review = Review.builder()
                .user(user)
                .product(product)
                .order(order)
                .rating(rating)
                .comment(request.getComment().trim())
                .materialRating(request.getMaterialRating() != null ? request.getMaterialRating() : rating)
                .fitRating(request.getFitRating() != null ? request.getFitRating() : rating)
                .colorRating(request.getColorRating() != null ? request.getColorRating() : rating)
                .productColor(purchasedItem.getColorSnapshot())
                .productSize(purchasedItem.getSizeSnapshot())
                .status(ReviewStatus.VISIBLE)
                .imageUrls(uploadedUrls)
                .build();

        Review saved;
        try {
            saved = reviewRepository.saveAndFlush(review);
        } catch (DataIntegrityViolationException ex) {
            throw BusinessException.conflict("Bạn đã đánh giá sản phẩm này cho đơn hàng đã chọn.", ex);
        }

        notificationService.notifyAdmins(
                NotificationType.NEW_REVIEW,
                saved.getId(),
                "/admin/reviews",
                "Đánh giá mới (" + rating + "★)",
                "Sản phẩm \"" + product.getName() + "\" vừa nhận đánh giá " + rating + " sao cho đơn " + order.getOrderCode()
        );

        log.info("Created review id={} for product={} order={} user={}",
                saved.getId(), productId, order.getId(), userId);
        return getProductReviews(productId, userId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReviewResponse> getMyReviews(Long userId) {
        return reviewRepository.findByUserIdWithDetails(userId).stream()
                .map(this::toReviewResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReviewOrderOption> getPendingReviewableItems(Long userId) {
        List<Order> deliveredOrders = reviewRepository.findAllDeliveredOrdersByUser(userId, OrderStatus.DELIVERED);
        List<Review> existingReviews = reviewRepository.findByUserIdWithDetails(userId);
        Set<String> reviewedKeys = new HashSet<>();
        for (Review r : existingReviews) {
            reviewedKeys.add(r.getOrder().getId() + ":" + r.getProduct().getId());
        }

        List<ReviewOrderOption> pending = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();
        for (Order order : deliveredOrders) {
            for (OrderItem item : order.getItems()) {
                if (item.getVariant() == null || item.getVariant().getProduct() == null) {
                    continue;
                }
                Product product = item.getVariant().getProduct();
                String key = order.getId() + ":" + product.getId();
                if (!reviewedKeys.contains(key) && seenKeys.add(key)) {
                    pending.add(ReviewOrderOption.builder()
                            .orderId(order.getId())
                            .orderCode(order.getOrderCode())
                            .productId(product.getId())
                            .productName(product.getName())
                            .productSlug(product.getSlug())
                            .productColor(item.getColorSnapshot())
                            .productSize(item.getSizeSnapshot())
                            .orderDate(order.getCreatedAt())
                            .build());
                }
            }
        }
        return pending;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AdminReviewResponse> getAdminReviews(
            int page, int size, Long productId, Integer rating, ReviewStatus status) {
        if (rating != null && (rating < 1 || rating > 5)) {
            throw BusinessException.badRequest("Số sao lọc phải từ 1 đến 5.");
        }
        int safePage = Math.max(page, 0);
        int safeSize = Math.max(1, Math.min(size, 100));
        PageRequest pageable = PageRequest.of(
                safePage,
                safeSize,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))
        );
        return reviewRepository.findAdminReviews(productId, rating, status, pageable)
                .map(this::toAdminReviewResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReviewedProductOption> getReviewedProducts() {
        return reviewRepository.findReviewedProducts().stream()
                .map(this::toReviewedProductOption)
                .toList();
    }

    @Override
    @Transactional
    public AdminReviewResponse updateReviewStatus(Long reviewId, ReviewStatus status) {
        if (status == null) {
            throw BusinessException.badRequest("Trạng thái duyệt đánh giá không hợp lệ.");
        }
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy đánh giá."));
        review.setStatus(status);
        Review saved = reviewRepository.saveAndFlush(review);
        log.info("Admin updated review id={} status to {}", reviewId, status);
        return toAdminReviewResponse(saved);
    }

    @Override
    @Transactional
    public void deleteAdminReview(Long reviewId) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy đánh giá."));
        reviewRepository.delete(review);
        reviewRepository.flush();
        log.info("Admin deleted review id={}", reviewId);
    }

    private List<String> uploadReviewImages(List<MultipartFile> images) {
        if (images == null || images.isEmpty()) {
            return new ArrayList<>();
        }
        List<MultipartFile> nonEmpty = images.stream()
                .filter(file -> file != null && !file.isEmpty())
                .toList();
        if (nonEmpty.size() > MAX_REVIEW_IMAGES) {
            throw BusinessException.badRequest("Chỉ được tải lên tối đa " + MAX_REVIEW_IMAGES + " ảnh đánh giá.");
        }

        List<String> urls = new ArrayList<>();
        for (MultipartFile file : nonEmpty) {
            String contentType = file.getContentType();
            if (contentType == null || !contentType.toLowerCase().startsWith("image/")) {
                throw BusinessException.badRequest("Ảnh đánh giá phải có định dạng hình ảnh hợp lệ (JPG, PNG, WEBP).");
            }
            if (file.getSize() > MAX_IMAGE_BYTES) {
                throw BusinessException.badRequest("Mỗi ảnh đánh giá không được vượt quá 5MB.");
            }
            try {
                urls.add(cloudinaryService.uploadImage(file, "utecommerce/reviews"));
            } catch (IOException | RuntimeException ex) {
                log.error("Failed to upload review image to Cloudinary", ex);
                throw BusinessException.badRequest("Không thể tải ảnh đánh giá lên Cloudinary. Vui lòng thử lại.");
            }
        }
        return urls;
    }

    private Product getExistingProduct(Long productId) {
        return productRepository.findById(productId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy sản phẩm."));
    }

    private ReviewOrderOption toReviewOrderOption(Order order, Long productId) {
        OrderItem matchedItem = order.getItems().stream()
                .filter(item -> item.getVariant() != null
                        && item.getVariant().getProduct() != null
                        && item.getVariant().getProduct().getId().equals(productId))
                .findFirst()
                .orElse(null);

        return ReviewOrderOption.builder()
                .orderId(order.getId())
                .orderCode(order.getOrderCode())
                .productId(productId)
                .productColor(matchedItem != null ? matchedItem.getColorSnapshot() : null)
                .productSize(matchedItem != null ? matchedItem.getSizeSnapshot() : null)
                .orderDate(order.getCreatedAt())
                .build();
    }

    private ReviewResponse toReviewResponse(Review review) {
        return ReviewResponse.builder()
                .id(review.getId())
                .productId(review.getProduct().getId())
                .productName(review.getProduct().getName())
                .productSlug(review.getProduct().getSlug())
                .orderCode(review.getOrder() != null ? review.getOrder().getOrderCode() : null)
                .authorName(review.getUser().getFullName())
                .rating(review.getRating())
                .comment(review.getComment())
                .materialRating(review.getMaterialRating())
                .fitRating(review.getFitRating())
                .colorRating(review.getColorRating())
                .productColor(review.getProductColor())
                .productSize(review.getProductSize())
                .status(review.getStatus())
                .verifiedPurchase(review.getOrder() != null)
                .imageUrls(review.getImageUrls() == null ? List.of() : List.copyOf(review.getImageUrls()))
                .createdAt(review.getCreatedAt())
                .build();
    }

    private AdminReviewResponse toAdminReviewResponse(Review review) {
        Product product = review.getProduct();
        String thumbnailUrl = null;
        if (product.getImages() != null && !product.getImages().isEmpty()) {
            thumbnailUrl = product.getImages().stream()
                    .filter(img -> Boolean.TRUE.equals(img.getIsPrimary()))
                    .map(ProductImage::getSecureUrl)
                    .findFirst()
                    .orElse(product.getImages().get(0).getSecureUrl());
        }

        return AdminReviewResponse.builder()
                .id(review.getId())
                .productId(product.getId())
                .productName(product.getName())
                .productSlug(product.getSlug())
                .productThumbnailUrl(thumbnailUrl)
                .orderId(review.getOrder() != null ? review.getOrder().getId() : null)
                .orderCode(review.getOrder() != null ? review.getOrder().getOrderCode() : null)
                .authorName(review.getUser().getFullName())
                .authorEmail(review.getUser().getEmail())
                .rating(review.getRating())
                .comment(review.getComment())
                .materialRating(review.getMaterialRating())
                .fitRating(review.getFitRating())
                .colorRating(review.getColorRating())
                .productColor(review.getProductColor())
                .productSize(review.getProductSize())
                .status(review.getStatus())
                .verifiedPurchase(review.getOrder() != null)
                .imageUrls(review.getImageUrls() == null ? List.of() : List.copyOf(review.getImageUrls()))
                .createdAt(review.getCreatedAt())
                .build();
    }

    private ReviewedProductOption toReviewedProductOption(ReviewedProductProjection projection) {
        return ReviewedProductOption.builder()
                .id(projection.getId())
                .name(projection.getName())
                .reviewCount(projection.getReviewCount())
                .build();
    }
}
