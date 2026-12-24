package com.utecommerce.repository;

import com.utecommerce.entity.ReturnRequest;
import com.utecommerce.entity.ReturnStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ReturnRequestRepository extends JpaRepository<ReturnRequest, Long> {

    Optional<ReturnRequest> findByOrderId(Long orderId);

    boolean existsByOrderId(Long orderId);

    @Query("SELECT rr FROM ReturnRequest rr JOIN FETCH rr.order o JOIN FETCH rr.user u " +
           "WHERE rr.user.id = :userId ORDER BY rr.createdAt DESC, rr.id DESC")
    List<ReturnRequest> findByUserIdWithDetails(@Param("userId") Long userId);

    @Query("SELECT DISTINCT rr FROM ReturnRequest rr JOIN FETCH rr.order o JOIN FETCH rr.user u LEFT JOIN FETCH rr.evidences " +
           "WHERE rr.id = :id")
    Optional<ReturnRequest> findByIdWithDetails(@Param("id") Long id);

    @Query(value = "SELECT rr FROM ReturnRequest rr JOIN FETCH rr.order o JOIN FETCH rr.user u " +
                   "WHERE (:status IS NULL OR rr.status = :status)",
           countQuery = "SELECT COUNT(rr) FROM ReturnRequest rr WHERE (:status IS NULL OR rr.status = :status)")
    Page<ReturnRequest> findAdminReturns(@Param("status") ReturnStatus status, Pageable pageable);

    @Query(value = "SELECT rr FROM ReturnRequest rr JOIN FETCH rr.order o JOIN FETCH rr.user u " +
                   "WHERE o.store.owner.id = :vendorUserId AND (:status IS NULL OR rr.status = :status)",
           countQuery = "SELECT COUNT(rr) FROM ReturnRequest rr JOIN rr.order o " +
                        "WHERE o.store.owner.id = :vendorUserId AND (:status IS NULL OR rr.status = :status)")
    Page<ReturnRequest> findVendorReturns(
            @Param("vendorUserId") Long vendorUserId,
            @Param("status") ReturnStatus status,
            Pageable pageable);

    long countByStatus(ReturnStatus status);

    @Query("SELECT COALESCE(SUM(rr.refundAmount), 0) FROM ReturnRequest rr " +
           "WHERE rr.status = com.utecommerce.entity.ReturnStatus.APPROVED")
    BigDecimal sumApprovedRefundAmount();

    @Query("SELECT COALESCE(SUM(o.totalAmount), 0) FROM Order o " +
           "WHERE o.status IN (com.utecommerce.entity.OrderStatus.DELIVERED, com.utecommerce.entity.OrderStatus.RETURNED)")
    BigDecimal sumDeliveredOrdersGrossRevenue();

    List<ReturnRequest> findByStatusAndResolvedAtBetween(
            ReturnStatus status,
            LocalDateTime start,
            LocalDateTime end);

    @Query("SELECT rr.order.id FROM ReturnRequest rr WHERE rr.user.id = :userId")
    List<Long> findReturnedOrderIdsByUserId(@Param("userId") Long userId);
}
