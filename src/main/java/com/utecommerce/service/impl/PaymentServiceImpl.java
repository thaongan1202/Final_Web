package com.utecommerce.service.impl;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.payment.PaymentCallback;
import com.utecommerce.dto.payment.PaymentResult;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.OrderStatusHistory;
import com.utecommerce.entity.Payment;
import com.utecommerce.entity.PaymentMethod;
import com.utecommerce.entity.PaymentTransactionStatus;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.PaymentRepository;
import com.utecommerce.service.PaymentGateway;
import com.utecommerce.service.PaymentService;
import com.utecommerce.service.WalletService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentServiceImpl implements PaymentService {

    static final String UNPAID = "UNPAID";
    static final String PAID = "PAID";
    static final String REFUNDED = "REFUNDED";
    private static final BigDecimal MIN_ONLINE_AMOUNT = new BigDecimal("10000");

    private final List<PaymentGateway> gateways;
    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final WalletService walletService;
    private final TransactionTemplate transactionTemplate;
    private final EntityManager entityManager;
    private final Clock clock;

    @Override
    public boolean isAvailable(PaymentMethod method) {
        return method == PaymentMethod.COD
                || gateways.stream().anyMatch(g -> g.supports(method) && g.isConfigured());
    }

    @Override
    public String startOnlinePayment(Long userId, String orderGroupCode, String clientIp) {
        // Lưu giao dịch và commit trước, rồi mới gọi cổng: không giữ transaction DB trong lúc chờ mạng
        Payment payment = Objects.requireNonNull(
                transactionTemplate.execute(tx -> createAttempt(userId, orderGroupCode)));
        try {
            return requireGateway(payment.getMethod()).createPaymentUrl(
                    payment.getTransactionRef(), payment.getAmount(), clientIp,
                    "Thanh toan don hang " + orderGroupCode);
        } catch (RuntimeException ex) {
            transactionTemplate.executeWithoutResult(tx -> paymentRepository.findById(payment.getId())
                    .ifPresent(p -> p.setStatus(PaymentTransactionStatus.FAILED)));
            throw ex;
        }
    }

    private Payment createAttempt(Long userId, String orderGroupCode) {
        List<Order> payable = orderRepository.findByOrderGroupCodeOrderById(orderGroupCode).stream()
                .filter(o -> isWaitingForPayment(o, userId))
                .toList();
        if (payable.isEmpty()) {
            throw BusinessException.badRequest("Không có đơn hàng nào đang chờ thanh toán.");
        }
        PaymentMethod method = PaymentMethod.valueOf(payable.get(0).getPaymentMethod());
        if (method == PaymentMethod.COD) {
            throw BusinessException.badRequest("Đơn COD sẽ được thanh toán khi nhận hàng.");
        }
        if (!isAvailable(method)) {
            throw BusinessException.badRequest("Phương thức " + method + " hiện không dùng được.");
        }
        BigDecimal amount = payable.stream().map(Order::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (amount.compareTo(MIN_ONLINE_AMOUNT) < 0) {
            throw BusinessException.badRequest("Đơn dưới 10.000đ chỉ hỗ trợ thanh toán COD.");
        }
        return paymentRepository.save(Payment.builder()
                .orderGroupCode(orderGroupCode)
                .method(method)
                .amount(amount)
                // Chỉ gồm chữ và số theo định dạng vnp_TxnRef
                .transactionRef(orderGroupCode.replaceAll("[^A-Za-z0-9]", "")
                        + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .build());
    }

    @Override
    public List<PaymentMethod> getSwitchableMethods(Order order) {
        if (isCod(order) || !isWaitingForPayment(order, order.getUser().getId())) {
            return List.of();
        }
        return PaymentMethod.offered().stream()
                .filter(m -> !m.name().equals(order.getPaymentMethod()) && isAvailable(m))
                .toList();
    }

    @Override
    @Transactional
    public void switchPaymentMethod(Long userId, String orderGroupCode, PaymentMethod target) {
        if (!PaymentMethod.offered().contains(target) || !isAvailable(target)) {
            throw BusinessException.badRequest("Phương thức " + target + " hiện không dùng được.");
        }
        // Khóa đơn trước rồi mới kiểm tra, vì callback của cổng cũ có thể đến cùng lúc
        List<Order> orders = orderRepository.findByGroupCodeForUpdate(orderGroupCode);
        orders.forEach(entityManager::refresh);
        List<Order> unpaid = orders.stream()
                .filter(o -> isWaitingForPayment(o, userId) && !isCod(o))
                .toList();
        if (unpaid.isEmpty()) {
            throw BusinessException.badRequest("Đơn hàng không còn chờ thanh toán online nên không đổi được phương thức.");
        }
        // Không đóng giao dịch cũ: nếu tiền vẫn về trễ, applyPaidAmount sẽ hoàn vào ví khách
        for (Order order : unpaid) {
            if (target.name().equals(order.getPaymentMethod())) {
                continue;
            }
            order.getStatusHistory().add(OrderStatusHistory.builder()
                    .order(order)
                    .fromStatus(order.getStatus())
                    .toStatus(order.getStatus())
                    .actor(order.getUser())
                    .note("Đổi phương thức thanh toán từ " + order.getPaymentMethod() + " sang " + target)
                    .build());
            order.setPaymentMethod(target.name());
            onOrderPlaced(order);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Order> findUnpaidOrder(Long userId, String orderGroupCode) {
        return orderRepository.findByOrderGroupCodeOrderById(orderGroupCode).stream()
                .filter(o -> isWaitingForPayment(o, userId) && !isCod(o))
                .findFirst();
    }

    @Override
    @Transactional
    public PaymentResult handleCallback(PaymentMethod method, Map<String, String> params) {
        PaymentGateway gateway = requireGateway(method);
        if (!gateway.verifyCallbackSignature(params)) {
            log.warn("Rejected {} callback with invalid signature", method);
            return new PaymentResult(PaymentResult.Code.INVALID_SIGNATURE, null);
        }
        PaymentCallback callback = gateway.parseCallback(params);
        Payment payment = paymentRepository.findByTransactionRefForUpdate(callback.transactionRef())
                .filter(p -> p.getMethod() == method)
                .orElse(null);
        if (payment == null) {
            return new PaymentResult(PaymentResult.Code.NOT_FOUND, null);
        }
        String groupCode = payment.getOrderGroupCode();
        if (payment.getAmount().compareTo(callback.amount()) != 0) {
            log.warn("{} callback amount mismatch ref={} expected={} actual={}",
                    method, callback.transactionRef(), payment.getAmount(), callback.amount());
            return new PaymentResult(PaymentResult.Code.INVALID_AMOUNT, groupCode);
        }
        if (payment.getStatus() != PaymentTransactionStatus.PENDING) {
            return new PaymentResult(payment.getStatus() == PaymentTransactionStatus.FAILED
                    ? PaymentResult.Code.ALREADY_FAILED : PaymentResult.Code.ALREADY_PAID, groupCode);
        }
        if (callback.outcome() == PaymentCallback.Outcome.PROCESSING) {
            return new PaymentResult(PaymentResult.Code.PROCESSING, groupCode);
        }

        payment.setSignatureVerified(true);
        payment.setGatewayTransactionId(callback.gatewayTransactionId());
        if (callback.outcome() == PaymentCallback.Outcome.FAILED) {
            payment.setStatus(PaymentTransactionStatus.FAILED);
            return new PaymentResult(PaymentResult.Code.FAILED, groupCode);
        }
        payment.setStatus(PaymentTransactionStatus.PAID);
        payment.setPaidAt(LocalDateTime.now(clock));
        applyPaidAmount(payment);
        return new PaymentResult(PaymentResult.Code.PAID, groupCode);
    }

    /**
     * Đánh dấu các đơn đang chờ là PAID. Phần tiền không còn đơn để trả
     * (đơn đã bị hủy hoặc đã đổi sang phương thức khác trong lúc thanh toán, hoặc khách trả hai lần) được hoàn về ví.
     */
    private void applyPaidAmount(Payment payment) {
        List<Order> orders = orderRepository.findByGroupCodeForUpdate(payment.getOrderGroupCode());
        BigDecimal remaining = payment.getAmount();
        for (Order order : orders) {
            entityManager.refresh(order);
            if (order.getStatus() == OrderStatus.CANCELLED || !UNPAID.equals(order.getPaymentStatus())
                    || !payment.getMethod().name().equals(order.getPaymentMethod())
                    || order.getTotalAmount().compareTo(remaining) > 0) {
                continue;
            }
            order.setPaymentStatus(PAID);
            remaining = remaining.subtract(order.getTotalAmount());
        }
        if (remaining.signum() > 0 && !orders.isEmpty()) {
            walletService.refundToCustomer(orders.get(0), remaining,
                    "Hoàn tiền " + payment.getMethod() + " cho nhóm đơn " + payment.getOrderGroupCode()
                            + " (đơn đã hủy, đổi phương thức hoặc thanh toán trùng)");
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void onOrderPlaced(Order order) {
        if (isCod(order)) {
            paymentRepository.save(Payment.builder()
                    .orderGroupCode(order.getOrderGroupCode())
                    .order(order)
                    .method(PaymentMethod.COD)
                    .amount(order.getTotalAmount())
                    .build());
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void onOrderDelivered(Order order) {
        if (isCod(order)) {
            order.setPaymentStatus(PAID);
            paymentRepository.findFirstByOrderId(order.getId()).ifPresent(payment -> {
                payment.setStatus(PaymentTransactionStatus.PAID);
                payment.setPaidAt(LocalDateTime.now(clock));
            });
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void onOrderCancelled(Order order) {
        if (isCod(order)) {
            paymentRepository.findFirstByOrderId(order.getId())
                    .ifPresent(payment -> payment.setStatus(PaymentTransactionStatus.FAILED));
        } else if (PAID.equals(order.getPaymentStatus())) {
            walletService.refundToCustomer(order, order.getTotalAmount(),
                    "Hoàn tiền đơn đã hủy #" + order.getOrderCode());
            markRefunded(order);
        }
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void onOrderReturned(Order order) {
        markRefunded(order);
    }

    private void markRefunded(Order order) {
        order.setPaymentStatus(REFUNDED);
        if (isCod(order)) {
            paymentRepository.findFirstByOrderId(order.getId())
                    .ifPresent(payment -> payment.setStatus(PaymentTransactionStatus.REFUNDED));
            return;
        }
        // Giao dịch online trả gộp nhiều đơn: chỉ là REFUNDED khi không còn đơn nào giữ tiền
        boolean anyStillPaid = orderRepository.findByOrderGroupCodeOrderById(order.getOrderGroupCode()).stream()
                .anyMatch(o -> !o.getId().equals(order.getId()) && PAID.equals(o.getPaymentStatus()));
        if (!anyStillPaid) {
            paymentRepository.findByOrderGroupCodeOrderByCreatedAtDesc(order.getOrderGroupCode()).stream()
                    .filter(p -> p.getStatus() == PaymentTransactionStatus.PAID)
                    .forEach(p -> p.setStatus(PaymentTransactionStatus.REFUNDED));
        }
    }

    private PaymentGateway requireGateway(PaymentMethod method) {
        return gateways.stream().filter(g -> g.supports(method)).findFirst()
                .orElseThrow(() -> BusinessException.badRequest("Phương thức thanh toán không được hỗ trợ."));
    }

    private static boolean isWaitingForPayment(Order order, Long userId) {
        return order.getUser().getId().equals(userId)
                && order.getStatus() == OrderStatus.PENDING_CONFIRMATION && UNPAID.equals(order.getPaymentStatus());
    }

    private static boolean isCod(Order order) {
        return PaymentMethod.COD.name().equals(order.getPaymentMethod());
    }
}
