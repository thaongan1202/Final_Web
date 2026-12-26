package com.utecommerce.service;

import com.utecommerce.dto.review.AdminReviewResponse;
import com.utecommerce.dto.review.CreateReviewRequest;
import com.utecommerce.dto.review.ProductReviewsResponse;
import com.utecommerce.dto.review.ReviewOrderOption;
import com.utecommerce.dto.review.ReviewResponse;
import com.utecommerce.dto.review.ReviewedProductOption;
import com.utecommerce.dto.review.SentimentSummaryDTO;
import com.utecommerce.entity.ReviewStatus;
import com.utecommerce.entity.SentimentLabel;
import org.springframework.data.domain.Page;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface ReviewService {

    ProductReviewsResponse getProductReviews(Long productId, Long currentUserId);

    ProductReviewsResponse createProductReview(
            Long productId,
            Long userId,
            CreateReviewRequest request,
            List<MultipartFile> images);

    List<ReviewResponse> getMyReviews(Long userId);

    List<ReviewOrderOption> getPendingReviewableItems(Long userId);

    Page<AdminReviewResponse> getAdminReviews(int page, int size, Long productId, Integer rating, ReviewStatus status);

    Page<AdminReviewResponse> getAdminReviews(
            int page,
            int size,
            Long productId,
            Integer rating,
            ReviewStatus status,
            SentimentLabel sentiment,
            Boolean needsReview);

    SentimentSummaryDTO getSentimentSummary();

    AdminReviewResponse analyzeReviewSentiment(Long reviewId);

    int analyzePendingReviews();

    List<ReviewedProductOption> getReviewedProducts();

    AdminReviewResponse updateReviewStatus(Long reviewId, ReviewStatus status);

    AdminReviewResponse replyToReview(Long reviewId, Long actorUserId, boolean isAdminOrManager, String replyContent);

    void deleteAdminReview(Long reviewId);
}
