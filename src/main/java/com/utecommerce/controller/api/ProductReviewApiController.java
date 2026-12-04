package com.utecommerce.controller.api;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.dto.common.ApiResponse;
import com.utecommerce.dto.review.CreateReviewRequest;
import com.utecommerce.dto.review.ProductReviewsResponse;
import com.utecommerce.service.ReviewService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/products/{productId}/reviews")
@RequiredArgsConstructor
public class ProductReviewApiController {

    private final ReviewService reviewService;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping
    public ResponseEntity<ApiResponse<ProductReviewsResponse>> getProductReviews(@PathVariable Long productId) {
        Long currentUserId = currentUserHelper.getCurrentUserIdOptional().orElse(null);
        return ResponseEntity.ok(ApiResponse.success(
                "Lấy danh sách đánh giá thành công",
                reviewService.getProductReviews(productId, currentUserId)));
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<ProductReviewsResponse>> createProductReview(
            @PathVariable Long productId,
            @Valid @RequestBody CreateReviewRequest request) {
        Long userId = currentUserHelper.requireCurrentUserId();
        ProductReviewsResponse response = reviewService.createProductReview(productId, userId, request, List.of());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Gửi đánh giá thành công", response));
    }
}
