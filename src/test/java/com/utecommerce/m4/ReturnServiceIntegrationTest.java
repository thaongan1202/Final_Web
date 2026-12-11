package com.utecommerce.m4;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.common.CloudinaryUploadResult;
import com.utecommerce.dto.returns.ReturnRequestResponse;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.ReturnStatus;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.User;
import com.utecommerce.repository.NotificationRepository;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.ReturnRequestRepository;
import com.utecommerce.repository.ReviewRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.CloudinaryService;
import com.utecommerce.service.OrderReturnFulfillmentContract;
import com.utecommerce.service.ReturnService;
import com.utecommerce.service.impl.ReturnServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class ReturnServiceIntegrationTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Autowired
    private ReturnService springReturnService;
    @Autowired
    private OrderRepository orderRepository;
    @Autowired
    private ReturnRequestRepository returnRequestRepository;
    @Autowired
    private ReviewRepository reviewRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ApplicationEventPublisher eventPublisher;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private CloudinaryService cloudinaryService;
    @MockitoBean
    private OrderReturnFulfillmentContract fulfillmentContract;

    private User customer;
    private User otherCustomer;
    private User admin;

    @BeforeEach
    void setUp() throws Exception {
        reviewRepository.deleteAll();
        returnRequestRepository.deleteAll();
        notificationRepository.deleteAll();
        orderRepository.deleteAll();

        customer = ensureUser("return-owner@test.com", "Khách Đổi Trả", Role.ROLE_USER);
        otherCustomer = ensureUser("return-other@test.com", "Khách Khác", Role.ROLE_USER);
        admin = ensureUser("return-admin@test.com", "Admin Test", Role.ROLE_ADMIN);

        when(cloudinaryService.uploadMediaAsset(any(), eq("utecommerce/returns")))
                .thenReturn(new CloudinaryUploadResult(
                        "utecommerce/returns/ev1",
                        "https://res.cloudinary.com/demo/image/upload/v1/evidence.jpg",
                        "IMAGE"));
    }

    @Test
    @DisplayName("M4-T05: Return window boundary - allowed at exact deadline, rejected 1 second after")
    void returnWindowBoundaryEnforced() {
        Order orderAtBoundary = createDeliveredOrder(customer, new BigDecimal("350000"));
        LocalDateTime deliveredTime = LocalDateTime.of(2026, 12, 1, 10, 0, 0);
        setOrderTimestamps(orderAtBoundary.getId(), deliveredTime);

        MockMultipartFile evidence = new MockMultipartFile(
                "evidenceFiles", "defect.jpg", "image/jpeg", "img".getBytes());

        // Exact 7-day boundary (2026-12-08 10:00:00) -> ALLOWED
        Clock exactDeadlineClock = fixedClock(deliveredTime.plusDays(7));
        ReturnServiceImpl serviceAtDeadline = buildServiceWithClock(exactDeadlineClock);
        ReturnRequestResponse created = serviceAtDeadline.createReturn(
                customer.getId(), orderAtBoundary.getId(),
                "Áo bị lỗi đường may ở cổ áo, xin đổi trả.", List.of(evidence));
        assertThat(created.getStatus()).isEqualTo(ReturnStatus.PENDING);
        assertThat(created.getEvidences()).hasSize(1);

        // 1 second past 7-day boundary (2026-12-08 10:00:01) -> REJECTED
        Order expiredOrder = createDeliveredOrder(customer, new BigDecimal("420000"));
        setOrderTimestamps(expiredOrder.getId(), deliveredTime);
        Clock expiredClock = fixedClock(deliveredTime.plusDays(7).plusSeconds(1));
        ReturnServiceImpl serviceAfterDeadline = buildServiceWithClock(expiredClock);

        assertThatThrownBy(() -> serviceAfterDeadline.createReturn(
                customer.getId(), expiredOrder.getId(),
                "Áo giao sai màu, muốn đổi trả sau hạn.", List.of(evidence)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        // Other user trying to return customer's order -> FORBIDDEN
        assertThatThrownBy(() -> serviceAtDeadline.createReturn(
                otherCustomer.getId(), expiredOrder.getId(),
                "Thử gửi yêu cầu cho đơn của người khác.", List.of(evidence)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("M4-T06: Evidence upload failure must not create an orphan ReturnRequest in DB")
    void evidenceUploadFailureCreatesNoOrphanRequest() throws Exception {
        Order order = createDeliveredOrder(customer, new BigDecimal("500000"));
        when(cloudinaryService.uploadMediaAsset(any(), eq("utecommerce/returns")))
                .thenThrow(new IOException("Cloudinary network failure"));

        MockMultipartFile evidence = new MockMultipartFile(
                "evidenceFiles", "broken.jpg", "image/jpeg", "img".getBytes());
        ReturnServiceImpl service = buildServiceWithClock(Clock.system(ZONE));

        assertThatThrownBy(() -> service.createReturn(
                customer.getId(), order.getId(),
                "Sản phẩm có lỗi kỹ thuật cần đổi trả.", List.of(evidence)))
                .isInstanceOf(BusinessException.class);

        assertThat(returnRequestRepository.count()).isZero();
    }

    @Test
    @DisplayName("Return approve invokes M3 contract without directly mutating Order status")
    void approveDelegatesToM3ContractWithoutMutatingOrderStatus() {
        Order order = createDeliveredOrder(customer, new BigDecimal("600000"));
        MockMultipartFile evidence = new MockMultipartFile(
                "evidenceFiles", "proof.jpg", "image/jpeg", "img".getBytes());

        ReturnRequestResponse pending = springReturnService.createReturn(
                customer.getId(), order.getId(),
                "Giao nhầm size M thay vì size L đã đặt.", List.of(evidence));

        ReturnRequestResponse approved = springReturnService.approve(
                pending.getId(), admin.getId(), "Đã xác minh ảnh minh chứng.");

        assertThat(approved.getStatus()).isEqualTo(ReturnStatus.APPROVED);
        assertThat(approved.getRefundAmount()).isEqualByComparingTo("600000");

        // Order status stays untouched by M4 directly; side effects are delegated to M3 contract
        Order reloadedOrder = orderRepository.findById(order.getId()).orElseThrow();
        assertThat(reloadedOrder.getStatus()).isEqualTo(OrderStatus.DELIVERED);
        verify(fulfillmentContract).onReturnApproved(
                eq(order.getId()), eq(pending.getId()), eq(new BigDecimal("600000.00")), eq(admin.getId()));
        assertThat(notificationRepository.count()).isGreaterThanOrEqualTo(2);
    }

    @Test
    @DisplayName("Return reject requires non-blank decisionNote and sets REJECTED with 0 refund")
    void rejectRequiresNoteAndNotifiesCustomer() {
        Order order = createDeliveredOrder(customer, new BigDecimal("300000"));
        MockMultipartFile evidence = new MockMultipartFile(
                "evidenceFiles", "proof2.jpg", "image/jpeg", "img".getBytes());

        ReturnRequestResponse pending = springReturnService.createReturn(
                customer.getId(), order.getId(),
                "Sản phẩm không giống mô tả, muốn trả lại.", List.of(evidence));

        assertThatThrownBy(() -> springReturnService.reject(pending.getId(), admin.getId(), "   "))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

        ReturnRequestResponse rejected = springReturnService.reject(
                pending.getId(), admin.getId(), "Ảnh minh chứng mờ, chưa thấy rõ tem mác sản phẩm.");
        assertThat(rejected.getStatus()).isEqualTo(ReturnStatus.REJECTED);
        assertThat(rejected.getRefundAmount()).isEqualByComparingTo("0");
        assertThat(rejected.getDecisionNote()).contains("tem mác");
    }

    private ReturnServiceImpl buildServiceWithClock(Clock clock) {
        return new ReturnServiceImpl(
                orderRepository,
                returnRequestRepository,
                userRepository,
                cloudinaryService,
                fulfillmentContract,
                eventPublisher,
                clock,
                7);
    }

    private Clock fixedClock(LocalDateTime ldt) {
        Instant instant = ldt.atZone(ZONE).toInstant();
        return Clock.fixed(instant, ZONE);
    }

    private void setOrderTimestamps(Long orderId, LocalDateTime time) {
        jdbcTemplate.update(
                "UPDATE orders SET created_at = ?, updated_at = ? WHERE id = ?",
                Timestamp.valueOf(time), Timestamp.valueOf(time), orderId);
    }

    private User ensureUser(String email, String fullName, Role role) {
        return userRepository.findByEmail(email).orElseGet(() -> userRepository.save(User.builder()
                .email(email)
                .password("encoded-pass")
                .fullName(fullName)
                .phone("0900000002")
                .role(role)
                .active(true)
                .build()));
    }

    private Order createDeliveredOrder(User user, BigDecimal total) {
        return orderRepository.saveAndFlush(Order.builder()
                .orderCode("RET-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .user(user)
                .status(OrderStatus.DELIVERED)
                .subtotal(total)
                .totalAmount(total)
                .recipientName(user.getFullName())
                .recipientPhone("0900000002")
                .shippingAddress("01 Võ Văn Ngân, Thủ Đức")
                .build());
    }
}
