package com.utecommerce.dto.review;

import com.utecommerce.entity.ReviewStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminReviewResponse {
    private Long id;
    private Long productId;
    private String productName;
    private String productSlug;
    private String productThumbnailUrl;
    private Long orderId;
    private String orderCode;
    private String authorName;
    private String authorEmail;
    private Integer rating;
    private String comment;
    private Integer materialRating;
    private Integer fitRating;
    private Integer colorRating;
    private String productColor;
    private String productSize;
    private ReviewStatus status;
    private boolean verifiedPurchase;
    private List<String> imageUrls;
    private String storeName;
    private String vendorReply;
    private LocalDateTime vendorRepliedAt;
    private LocalDateTime createdAt;
}
