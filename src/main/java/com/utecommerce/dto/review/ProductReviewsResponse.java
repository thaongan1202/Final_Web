package com.utecommerce.dto.review;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductReviewsResponse {
    private List<ReviewResponse> reviews;
    private double averageRating;
    private int totalReviews;
    private Map<Integer, Long> ratingBreakdown;
    private boolean canReview;
    private List<ReviewOrderOption> eligibleOrders;
    private List<Long> reviewedOrderIds;
    private String eligibilityMessage;
}
