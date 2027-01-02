package com.utecommerce.repository;

import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.Review;
import com.utecommerce.entity.ReviewStatus;
import com.utecommerce.entity.SentimentLabel;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ReviewRepository extends JpaRepository<Review, Long> {

    boolean existsByUserIdAndProductIdAndOrderId(Long userId, Long productId, Long orderId);

    @Query("SELECT r FROM Review r JOIN FETCH r.user u " +
           "WHERE r.product.id = :productId AND r.status = :status " +
           "ORDER BY r.createdAt DESC, r.id DESC")
    List<Review> findByProductIdAndStatusOrderByCreatedAtDesc(
            @Param("productId") Long productId,
            @Param("status") ReviewStatus status);

    @Query("SELECT r FROM Review r JOIN FETCH r.product p JOIN FETCH r.order o " +
           "WHERE r.user.id = :userId ORDER BY r.createdAt DESC, r.id DESC")
    List<Review> findByUserIdWithDetails(@Param("userId") Long userId);

    @Query(value = "SELECT r FROM Review r JOIN FETCH r.product p JOIN FETCH r.user u JOIN FETCH r.order o " +
                   "WHERE (:productId IS NULL OR p.id = :productId) " +
                   "AND (:rating IS NULL OR r.rating = :rating) " +
                   "AND (:status IS NULL OR r.status = :status) " +
                   "AND (:sentiment IS NULL OR r.sentimentLabel = :sentiment) " +
                   "AND (:needsReview IS NULL OR r.sentimentNeedsReview = :needsReview)",
           countQuery = "SELECT COUNT(r) FROM Review r " +
                        "WHERE (:productId IS NULL OR r.product.id = :productId) " +
                        "AND (:rating IS NULL OR r.rating = :rating) " +
                        "AND (:status IS NULL OR r.status = :status) " +
                        "AND (:sentiment IS NULL OR r.sentimentLabel = :sentiment) " +
                        "AND (:needsReview IS NULL OR r.sentimentNeedsReview = :needsReview)")
    Page<Review> findAdminReviews(
            @Param("productId") Long productId,
            @Param("rating") Integer rating,
            @Param("status") ReviewStatus status,
            @Param("sentiment") SentimentLabel sentiment,
            @Param("needsReview") Boolean needsReview,
            Pageable pageable);

    List<Review> findBySentimentLabelIsNull();

    long countBySentimentLabel(SentimentLabel sentimentLabel);

    long countBySentimentLabelIsNotNull();

    long countBySentimentLabelIsNull();

    long countBySentimentNeedsReviewTrue();

    long countBySentimentSource(String sentimentSource);

    @Query("SELECT r.product.id AS id, r.product.name AS name, COUNT(r) AS reviewCount " +
           "FROM Review r GROUP BY r.product.id, r.product.name ORDER BY r.product.name ASC")
    List<ReviewedProductProjection> findReviewedProducts();

    @Query("SELECT DISTINCT o FROM Order o JOIN o.items item JOIN item.variant v " +
           "WHERE o.user.id = :userId " +
           "AND v.product.id = :productId " +
           "AND o.status = :status " +
           "ORDER BY o.createdAt DESC")
    List<Order> findDeliveredOrdersWithProduct(
            @Param("userId") Long userId,
            @Param("productId") Long productId,
            @Param("status") OrderStatus status);

    @Query("SELECT DISTINCT o FROM Order o JOIN FETCH o.items item LEFT JOIN FETCH item.variant v LEFT JOIN FETCH v.product p " +
           "WHERE o.user.id = :userId AND o.status = :status " +
           "ORDER BY o.createdAt DESC")
    List<Order> findAllDeliveredOrdersByUser(
            @Param("userId") Long userId,
            @Param("status") OrderStatus status);

    @Query("SELECT r.order.id FROM Review r " +
           "WHERE r.user.id = :userId AND r.product.id = :productId AND r.order.id IN :orderIds")
    List<Long> findReviewedOrderIds(
            @Param("userId") Long userId,
            @Param("productId") Long productId,
            @Param("orderIds") List<Long> orderIds);

    @Query("SELECT CASE WHEN COUNT(o) > 0 THEN true ELSE false END " +
           "FROM Order o JOIN o.items item JOIN item.variant v " +
           "WHERE o.id = :orderId " +
           "AND o.user.id = :userId " +
           "AND v.product.id = :productId " +
           "AND o.status = :status")
    boolean existsDeliveredPurchase(
            @Param("orderId") Long orderId,
            @Param("userId") Long userId,
            @Param("productId") Long productId,
            @Param("status") OrderStatus status);

    @Query("SELECT AVG(r.rating) FROM Review r WHERE r.product.id = :productId AND r.status = :status")
    Double calculateAverageRatingByProductIdAndStatus(
            @Param("productId") Long productId,
            @Param("status") ReviewStatus status);

    @Query("SELECT COUNT(r) FROM Review r WHERE r.product.id = :productId AND r.status = :status")
    long countByProductIdAndStatus(
            @Param("productId") Long productId,
            @Param("status") ReviewStatus status);

    @Query("SELECT r.rating, COUNT(r) FROM Review r " +
           "WHERE r.product.id = :productId AND r.status = :status GROUP BY r.rating")
    List<Object[]> countRatingBreakdownByProductIdAndStatus(
            @Param("productId") Long productId,
            @Param("status") ReviewStatus status);

    @Query("SELECT AVG(r.rating) FROM Review r WHERE r.status = com.utecommerce.entity.ReviewStatus.VISIBLE")
    Double calculateOverallVisibleAverageRating();

    /** Mỗi dòng: [productId, điểm trung bình]. */
    @Query("SELECT r.product.id, AVG(r.rating) FROM Review r WHERE r.status = :status GROUP BY r.product.id")
    List<Object[]> averageRatingByProduct(@Param("status") ReviewStatus status);

    /** Mỗi dòng: [storeId, điểm trung bình]. */
    @Query("SELECT r.product.store.id, AVG(r.rating) FROM Review r WHERE r.status = :status GROUP BY r.product.store.id")
    List<Object[]> averageRatingByStore(@Param("status") ReviewStatus status);

    @Query("SELECT AVG(r.rating) FROM Review r " +
           "WHERE r.product.store.id = :storeId AND r.status = :status")
    Double calculateAverageRatingByStoreIdAndStatus(
            @Param("storeId") Long storeId,
            @Param("status") ReviewStatus status);

    long countByStatus(ReviewStatus status);
}
