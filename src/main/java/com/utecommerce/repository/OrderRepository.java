package com.utecommerce.repository;

import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {
    Optional<Order> findByOrderCode(String orderCode);
    List<Order> findByUserIdOrderByCreatedAtDesc(Long userId);
    Page<Order> findByUserId(Long userId, Pageable pageable);
    Page<Order> findByStatus(OrderStatus status, Pageable pageable);
    long countByStatus(OrderStatus status);

    boolean existsByOrderCode(String orderCode);

    Optional<Order> findByOrderCodeAndUserId(String orderCode, Long userId);

    @EntityGraph(attributePaths = "store")
    Page<Order> findByUserIdAndStatusIn(Long userId, Collection<OrderStatus> statuses, Pageable pageable);

    List<Order> findByOrderGroupCodeOrderById(String orderGroupCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.orderGroupCode = :groupCode ORDER BY o.id")
    List<Order> findByGroupCodeForUpdate(@Param("groupCode") String groupCode);

    @EntityGraph(attributePaths = {"user", "store", "shipper"})
    @Query("SELECT o FROM Order o WHERE (:status IS NULL OR o.status = :status) " +
           "AND (:keyword IS NULL OR LOWER(o.orderCode) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "     OR LOWER(o.recipientName) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "     OR o.recipientPhone LIKE CONCAT('%', :keyword, '%'))")
    Page<Order> searchAdminOrders(@Param("status") OrderStatus status, @Param("keyword") String keyword, Pageable pageable);

    /** Dùng khi bổ sung lịch sử cho đơn mẫu cũ: các bước lấy theo giờ đặt đơn thay vì giờ khởi động server. */
    @Modifying
    @Query("UPDATE OrderStatusHistory h SET h.createdAt = :time WHERE h.order.id = :orderId")
    void alignHistoryTimeWithOrder(@Param("orderId") Long orderId, @Param("time") LocalDateTime time);

    /** Đơn online chưa trả tiền quá hạn, dùng để tự hủy và trả lại tồn kho. */
    @Query("SELECT o.id FROM Order o WHERE o.status = com.utecommerce.entity.OrderStatus.PENDING_CONFIRMATION " +
           "AND o.paymentMethod <> 'COD' AND o.paymentStatus = 'UNPAID' AND o.createdAt < :before")
    List<Long> findExpiredUnpaidOnlineOrderIds(@Param("before") LocalDateTime before);

    /** Đơn có yêu cầu hủy từ khách quá 48h chưa phản hồi và chưa hoàn tất giao/hủy. */
    @Query("SELECT o.id FROM Order o WHERE o.cancelRequestStatus = com.utecommerce.entity.Order$CancelRequestStatus.PENDING " +
           "AND o.cancelRequestedAt < :before " +
           "AND o.status NOT IN (com.utecommerce.entity.OrderStatus.DELIVERED, " +
           "com.utecommerce.entity.OrderStatus.CANCELLED, " +
           "com.utecommerce.entity.OrderStatus.RETURN_REQUESTED, " +
           "com.utecommerce.entity.OrderStatus.RETURNED)")
    List<Long> findExpiredPendingCancelRequestOrderIds(@Param("before") LocalDateTime before);

    // ===== Shipper =====

    @EntityGraph(attributePaths = "store")
    Page<Order> findByShipperIdAndStatusIn(Long shipperId, Collection<OrderStatus> statuses, Pageable pageable);

    @EntityGraph(attributePaths = "store")
    Page<Order> findByShipperIsNullAndStatus(OrderStatus status, Pageable pageable);

    /** Nhận đơn có điều kiện: chỉ 1 shipper thành công dù nhiều người bấm cùng lúc. */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE Order o SET o.shipper = :shipper WHERE o.id = :orderId AND o.shipper IS NULL " +
           "AND o.status = com.utecommerce.entity.OrderStatus.READY_FOR_PICKUP")
    int claimForShipper(@Param("orderId") Long orderId, @Param("shipper") User shipper);

    @Query("SELECT o.status, COUNT(o) FROM Order o WHERE o.shipper.id = :shipperId GROUP BY o.status")
    List<Object[]> countByStatusForShipper(@Param("shipperId") Long shipperId);

    /** Tiền mặt shipper đã thu hộ, tính cả đơn sau đó khách trả hàng. */
    @Query("SELECT COALESCE(SUM(o.totalAmount), 0) FROM Order o WHERE o.shipper.id = :shipperId " +
           "AND o.paymentMethod = 'COD' AND o.status IN :statuses")
    BigDecimal sumCodCollected(@Param("shipperId") Long shipperId, @Param("statuses") Collection<OrderStatus> statuses);

    // ===== Vendor (Store) =====

    @EntityGraph(attributePaths = {"user", "shipper"})
    @Query("SELECT o FROM Order o WHERE o.store.id = :storeId " +
           "AND (:status IS NULL OR o.status = :status)")
    Page<Order> findVendorOrders(@Param("storeId") Long storeId, @Param("status") OrderStatus status, Pageable pageable);

    long countByStoreId(Long storeId);

    long countByStoreIdAndStatus(Long storeId, OrderStatus status);

    @Query("SELECT COALESCE(SUM(o.subtotal), 0), COALESCE(SUM(o.commissionAmount), 0), COALESCE(SUM(o.storeNetAmount), 0) " +
           "FROM Order o WHERE o.store.id = :storeId AND o.status = com.utecommerce.entity.OrderStatus.DELIVERED")
    Object[] sumVendorDeliveredFinancials(@Param("storeId") Long storeId);
}
