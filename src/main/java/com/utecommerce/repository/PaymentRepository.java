package com.utecommerce.repository;

import com.utecommerce.entity.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {
    List<Payment> findByOrderGroupCodeOrderByCreatedAtDesc(String orderGroupCode);
    Optional<Payment> findByGatewayTransactionId(String gatewayTransactionId);
    Optional<Payment> findFirstByOrderId(Long orderId);
    Optional<Payment> findByTransactionRef(String transactionRef);

    /** Khóa giao dịch để IPN và Return URL đến cùng lúc chỉ được xử lý một lần. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.transactionRef = :ref")
    Optional<Payment> findByTransactionRefForUpdate(@Param("ref") String ref);
}
