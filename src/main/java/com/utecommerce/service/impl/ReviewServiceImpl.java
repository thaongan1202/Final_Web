package com.utecommerce.service.impl;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.common.CloudinaryUploadResult;
import com.utecommerce.dto.review.AdminReviewResponse;
import com.utecommerce.dto.review.CreateReviewRequest;
import com.utecommerce.dto.review.ProductReviewsResponse;
import com.utecommerce.dto.review.ReviewOrderOption;
import com.utecommerce.dto.review.ReviewResponse;
import com.utecommerce.dto.review.ReviewedProductOption;
import com.utecommerce.dto.review.SentimentAnalysisResult;
import com.utecommerce.dto.review.SentimentSummaryDTO;
import com.utecommerce.entity.NotificationType;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderItem;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductImage;
import com.utecommerce.entity.Review;
import com.utecommerce.entity.ReviewStatus;
import com.utecommerce.entity.SentimentLabel;
import com.utecommerce.entity.Store;
import com.utecommerce.entity.User;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.ReviewRepository;
import com.utecommerce.repository.ReviewedProductProjection;
import com.utecommerce.repository.StoreRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.CloudinaryService;
import com.utecommerce.service.NotificationService;
import com.utecommerce.service.ReviewService;
import com.utecommerce.service.SentimentAnalysisService;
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
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReviewServiceImpl implements ReviewService {

    private static final int MIN_COMMENT_LENGTH = 50;
    private static final int MAX_REVIEW_MEDIA_FILES = 5;
    private static final long MAX_MEDIA_BYTES = 10L * 1024 * 1024;

    private final ReviewRepository reviewRepository;
    private final ProductRepository productRepository;
    private final StoreRepository storeRepository;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final CloudinaryService cloudinaryService;
    private final NotificationService notificationService;
    private final SentimentAnalysisService sentimentAnalysisService;
    private final Clock clock;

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
            eligibilityMessage = "Chọn đơn hàng đã nhận để gửi đánh giá (bình luận tối thiểu 50 ký tự, hỗ trợ ảnh/video).";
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
            List<MultipartFile> mediaFiles) {
        if (userId == null) {
            throw BusinessException.forbidden("Vui lòng đăng nhập để đánh giá sản phẩm.");
        }
        if (request.getComment() == null || request.getComment().trim().length() < MIN_COMMENT_LENGTH) {
            throw BusinessException.badRequest(
                    "Nội dung bình luận đánh giá phải có tối thiểu " + MIN_COMMENT_LENGTH + " ký tự.");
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

        List<String> uploadedUrls = uploadReviewMedia(mediaFiles);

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

        applySentiment(review, sentimentAnalysisService.analyze(
                review.getComment(), rating, product.getId(), product.getName()));

        Review saved;
        try {
            saved = reviewRepository.saveAndFlush(review);
        } catch (DataIntegrityViolationException ex) {
            throw BusinessException.conflict("Bạn đã đánh giá sản phẩm này cho đơn hàng đã chọn.", ex);
        }

        syncProductAndStoreRating(product);

        notificationService.notifyAdmins(
                NotificationType.NEW_REVIEW,
                saved.getId(),
                "/admin/reviews",
                "Đánh giá mới (" + rating + "★)",
                "Sản phẩm \"" + product.getName() + "\" vừa nhận đánh giá " + rating + " sao cho đơn " + order.getOrderCode()
        );

        if (product.getStore() != null && product.getStore().getOwner() != null
                && !product.getStore().getOwner().getId().equals(userId)) {
            notificationService.notifyUser(
                    product.getStore().getOwner().getId(),
                    NotificationType.NEW_REVIEW,
                    saved.getId(),
                    "/products/" + product.getSlug() + "#reviews",
                    "Shop có đánh giá mới (" + rating + "★)",
                    "Khách hàng vừa đánh giá sản phẩm \"" + product.getName() + "\" của shop bạn."
            );
        }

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
        return getAdminReviews(page, size, productId, rating, status, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AdminReviewResponse> getAdminReviews(
            int page,
            int size,
            Long productId,
            Integer rating,
            ReviewStatus status,
            SentimentLabel sentiment,
            Boolean needsReview) {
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
        return reviewRepository.findAdminReviews(productId, rating, status, sentiment, needsReview, pageable)
                .map(this::toAdminReviewResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public SentimentSummaryDTO getSentimentSummary() {
        long totalAnalyzed = reviewRepository.countBySentimentLabelIsNotNull();
        long pendingAnalysis = reviewRepository.countBySentimentLabelIsNull();
        long positive = reviewRepository.countBySentimentLabel(SentimentLabel.POSITIVE);
        long negative = reviewRepository.countBySentimentLabel(SentimentLabel.NEGATIVE);
        long neutral = reviewRepository.countBySentimentLabel(SentimentLabel.NEUTRAL);
        long mixed = reviewRepository.countBySentimentLabel(SentimentLabel.MIXED);
        long needsReview = reviewRepository.countBySentimentNeedsReviewTrue();
        long cloudApiCount = reviewRepository.countBySentimentSource(SentimentAnalysisServiceImpl.SOURCE_CLOUD_API);

        double satisfactionRate = totalAnalyzed == 0 ? 0.0 : roundPercent((double) positive * 100.0 / totalAnalyzed);
        double negativeRate = totalAnalyzed == 0 ? 0.0 : roundPercent((double) negative * 100.0 / totalAnalyzed);
        double attentionRate = totalAnalyzed == 0 ? 0.0 : roundPercent((double) needsReview * 100.0 / totalAnalyzed);

        return SentimentSummaryDTO.builder()
                .totalAnalyzed(totalAnalyzed)
                .pendingAnalysis(pendingAnalysis)
                .positiveCount(positive)
                .negativeCount(negative)
                .neutralCount(neutral)
                .mixedCount(mixed)
                .needsReviewCount(needsReview)
                .cloudApiCount(cloudApiCount)
                .satisfactionRate(satisfactionRate)
                .negativeRate(negativeRate)
                .attentionRate(attentionRate)
                .cloudConfigured(sentimentAnalysisService.isCloudConfigured())
                .build();
    }

    @Override
    @Transactional
    public AdminReviewResponse analyzeReviewSentiment(Long reviewId) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy đánh giá."));
        Product product = review.getProduct();
        SentimentAnalysisResult result = sentimentAnalysisService.analyze(
                review.getComment(), review.getRating(), product.getId(), product.getName());
        applySentiment(review, result);
        Review saved = reviewRepository.saveAndFlush(review);
        log.info("Re-analyzed sentiment for review id={}: label={}, source={}",
                reviewId, result.getLabel(), result.getSource());
        return toAdminReviewResponse(saved);
    }

    @Override
    @Transactional
    public int analyzePendingReviews() {
        List<Review> pending = reviewRepository.findBySentimentLabelIsNull();
        for (Review review : pending) {
            Product product = review.getProduct();
            SentimentAnalysisResult result = sentimentAnalysisService.analyze(
                    review.getComment(),
                    review.getRating(),
                    product != null ? product.getId() : null,
                    product != null ? product.getName() : null);
            applySentiment(review, result);
        }
        if (!pending.isEmpty()) {
            reviewRepository.saveAllAndFlush(pending);
        }
        return pending.size();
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
        syncProductAndStoreRating(saved.getProduct());
        log.info("Updated review id={} status to {}", reviewId, status);
        return toAdminReviewResponse(saved);
    }

    @Override
    @Transactional
    public AdminReviewResponse replyToReview(
            Long reviewId, Long actorUserId, boolean isAdminOrManager, String replyContent) {
        if (replyContent == null || replyContent.isBlank()) {
            throw BusinessException.badRequest("Nội dung phản hồi đánh giá không được để trống.");
        }
        if (replyContent.trim().length() > 1000) {
            throw BusinessException.badRequest("Nội dung phản hồi tối đa 1000 ký tự.");
        }

        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy đánh giá."));
        Product product = review.getProduct();

        if (!isAdminOrManager) {
            boolean ownsStore = product.getStore() != null
                    && product.getStore().getOwner() != null
                    && product.getStore().getOwner().getId().equals(actorUserId);
            if (!ownsStore) {
                throw BusinessException.forbidden("Bạn chỉ có quyền phản hồi đánh giá cho sản phẩm thuộc Shop của mình.");
            }
        }

        review.setVendorReply(replyContent.trim());
        review.setVendorRepliedAt(LocalDateTime.now(clock));
        Review saved = reviewRepository.saveAndFlush(review);

        notificationService.notifyUser(
                review.getUser().getId(),
                NotificationType.VENDOR_REPLY,
                saved.getId(),
                "/products/" + product.getSlug() + "#reviews",
                "Phản hồi cho đánh giá của bạn",
                "Cửa hàng đã phản hồi đánh giá của bạn cho sản phẩm \"" + product.getName() + "\"."
        );

        return toAdminReviewResponse(saved);
    }

    @Override
    @Transactional
    public void deleteAdminReview(Long reviewId) {
        Review review = reviewRepository.findById(reviewId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy đánh giá."));
        Product product = review.getProduct();
        reviewRepository.delete(review);
        reviewRepository.flush();
        syncProductAndStoreRating(product);
        log.info("Admin deleted review id={}", reviewId);
    }

    private void syncProductAndStoreRating(Product product) {
        Double prodAvg = reviewRepository.calculateAverageRatingByProductIdAndStatus(
                product.getId(), ReviewStatus.VISIBLE);
        product.setRatingAvg(prodAvg == null ? 0.0 : Math.round(prodAvg * 10.0) / 10.0);
        productRepository.save(product);

        Store store = product.getStore();
        if (store != null) {
            Double storeAvg = reviewRepository.calculateAverageRatingByStoreIdAndStatus(
                    store.getId(), ReviewStatus.VISIBLE);
            store.setRatingAvg(storeAvg == null ? 0.0 : Math.round(storeAvg * 10.0) / 10.0);
            storeRepository.save(store);
        }
    }

    private List<String> uploadReviewMedia(List<MultipartFile> mediaFiles) {
        if (mediaFiles == null || mediaFiles.isEmpty()) {
            return new ArrayList<>();
        }
        List<MultipartFile> nonEmpty = mediaFiles.stream()
                .filter(file -> file != null && !file.isEmpty())
                .toList();
        if (nonEmpty.size() > MAX_REVIEW_MEDIA_FILES) {
            throw BusinessException.badRequest("Chỉ được tải lên tối đa " + MAX_REVIEW_MEDIA_FILES + " ảnh/video đánh giá.");
        }

        List<String> urls = new ArrayList<>();
        for (MultipartFile file : nonEmpty) {
            String contentType = file.getContentType();
            if (contentType == null
                    || (!contentType.toLowerCase().startsWith("image/")
                    && !contentType.toLowerCase().startsWith("video/"))) {
                throw BusinessException.badRequest("Tệp đánh giá phải là hình ảnh (JPG/PNG/WEBP) hoặc video (MP4/WEBM) hợp lệ.");
            }
            if (file.getSize() > MAX_MEDIA_BYTES) {
                throw BusinessException.badRequest("Mỗi tệp ảnh/video đánh giá không được vượt quá 10MB.");
            }
            try {
                CloudinaryUploadResult uploaded = cloudinaryService.uploadMediaAsset(file, "utecommerce/reviews");
                urls.add(uploaded.secureUrl());
            } catch (IOException | RuntimeException ex) {
                log.error("Failed to upload review media to Cloudinary", ex);
                throw BusinessException.badRequest("Không thể tải ảnh/video đánh giá lên Cloudinary. Vui lòng thử lại.");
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
        Product product = review.getProduct();
        return ReviewResponse.builder()
                .id(review.getId())
                .productId(product.getId())
                .productName(product.getName())
                .productSlug(product.getSlug())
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
                .storeName(product.getStore() != null ? product.getStore().getName() : null)
                .vendorReply(review.getVendorReply())
                .vendorRepliedAt(review.getVendorRepliedAt())
                .sentimentLabel(review.getSentimentLabel())
                .sentimentScore(review.getSentimentScore())
                .sentimentPos(review.getSentimentPos())
                .sentimentNeg(review.getSentimentNeg())
                .sentimentNeu(review.getSentimentNeu())
                .sentimentMixed(review.getSentimentMixed())
                .sentimentKeyPhrases(splitCsv(review.getSentimentKeyPhrases()))
                .sentimentNeedsReview(review.getSentimentNeedsReview())
                .sentimentReasons(splitCsv(review.getSentimentReasons()))
                .sentimentSource(review.getSentimentSource())
                .cloudReviewId(review.getCloudReviewId())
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
                .storeName(product.getStore() != null ? product.getStore().getName() : null)
                .vendorReply(review.getVendorReply())
                .vendorRepliedAt(review.getVendorRepliedAt())
                .sentimentLabel(review.getSentimentLabel())
                .sentimentScore(review.getSentimentScore())
                .sentimentPos(review.getSentimentPos())
                .sentimentNeg(review.getSentimentNeg())
                .sentimentNeu(review.getSentimentNeu())
                .sentimentMixed(review.getSentimentMixed())
                .sentimentKeyPhrases(splitCsv(review.getSentimentKeyPhrases()))
                .sentimentNeedsReview(review.getSentimentNeedsReview())
                .sentimentReasons(splitCsv(review.getSentimentReasons()))
                .sentimentSource(review.getSentimentSource())
                .cloudReviewId(review.getCloudReviewId())
                .createdAt(review.getCreatedAt())
                .build();
    }

    private void applySentiment(Review review, SentimentAnalysisResult result) {
        if (result == null) {
            return;
        }
        review.setSentimentLabel(result.getLabel());
        review.setSentimentScore(result.getConfidence());
        review.setSentimentPos(result.getPositiveScore());
        review.setSentimentNeg(result.getNegativeScore());
        review.setSentimentNeu(result.getNeutralScore());
        review.setSentimentMixed(result.getMixedScore());
        review.setSentimentKeyPhrases(joinCsv(result.getKeyPhrases(), 1000));
        review.setSentimentNeedsReview(result.isNeedsReview());
        review.setSentimentReasons(joinCsv(result.getReviewReasons(), 500));
        review.setSentimentSource(result.getSource());
        review.setCloudReviewId(result.getCloudReviewId());
    }

    private String joinCsv(List<String> values, int maxLength) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        String joined = String.join(",", values);
        return joined.length() <= maxLength ? joined : joined.substring(0, maxLength);
    }

    private List<String> splitCsv(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private double roundPercent(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private ReviewedProductOption toReviewedProductOption(ReviewedProductProjection projection) {
        return ReviewedProductOption.builder()
                .id(projection.getId())
                .name(projection.getName())
                .reviewCount(projection.getReviewCount())
                .build();
    }
}
