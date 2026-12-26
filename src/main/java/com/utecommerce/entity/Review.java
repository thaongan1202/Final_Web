package com.utecommerce.entity;

import com.utecommerce.common.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(
        name = "reviews",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_reviews_order_user_product",
                columnNames = {"order_id", "user_id", "product_id"}
        ),
        indexes = {
                @Index(name = "idx_reviews_product_status", columnList = "product_id, status"),
                @Index(name = "idx_reviews_user", columnList = "user_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Review extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Column(nullable = false)
    private Integer rating;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String comment;

    @Column(name = "material_rating")
    private Integer materialRating;

    @Column(name = "fit_rating")
    private Integer fitRating;

    @Column(name = "color_rating")
    private Integer colorRating;

    @Column(name = "product_color", length = 50)
    private String productColor;

    @Column(name = "product_size", length = 50)
    private String productSize;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private ReviewStatus status = ReviewStatus.VISIBLE;

    @Column(name = "vendor_reply", columnDefinition = "TEXT")
    private String vendorReply;

    @Column(name = "vendor_replied_at")
    private LocalDateTime vendorRepliedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "sentiment_label", length = 20)
    private SentimentLabel sentimentLabel;

    @Column(name = "sentiment_score")
    private Double sentimentScore;

    @Column(name = "sentiment_pos")
    private Double sentimentPos;

    @Column(name = "sentiment_neg")
    private Double sentimentNeg;

    @Column(name = "sentiment_neu")
    private Double sentimentNeu;

    @Column(name = "sentiment_mixed")
    private Double sentimentMixed;

    @Column(name = "sentiment_key_phrases", length = 1000)
    private String sentimentKeyPhrases;

    @Column(name = "sentiment_needs_review")
    @Builder.Default
    private Boolean sentimentNeedsReview = false;

    @Column(name = "sentiment_reasons", length = 500)
    private String sentimentReasons;

    @Column(name = "sentiment_source", length = 30)
    private String sentimentSource;

    @Column(name = "cloud_review_id", length = 100)
    private String cloudReviewId;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "review_images", joinColumns = @JoinColumn(name = "review_id"))
    @OrderColumn(name = "image_order")
    @Column(name = "image_url", nullable = false, length = 1000)
    @Builder.Default
    private List<String> imageUrls = new ArrayList<>();
}
