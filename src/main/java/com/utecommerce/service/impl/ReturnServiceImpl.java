package com.utecommerce.service.impl;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.common.CloudinaryUploadResult;
import com.utecommerce.dto.returns.EligibleReturnOrderDTO;
import com.utecommerce.dto.returns.ReturnEvidenceResponse;
import com.utecommerce.dto.returns.ReturnRequestResponse;
import com.utecommerce.dto.returns.ReturnStatisticsResponse;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.ReturnEvidence;
import com.utecommerce.entity.ReturnRequest;
import com.utecommerce.entity.ReturnStatus;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.Store;
import com.utecommerce.entity.User;
import com.utecommerce.entity.WalletTransaction;
import com.utecommerce.entity.WalletTransactionType;
import com.utecommerce.event.ReturnDecisionEvent;
import com.utecommerce.event.ReturnRequestedEvent;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.ReturnRequestRepository;
import com.utecommerce.repository.StoreRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.repository.WalletTransactionRepository;
import com.utecommerce.service.CloudinaryService;
import com.utecommerce.service.OrderReturnFulfillmentContract;
import com.utecommerce.service.ReturnService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@Slf4j
public class ReturnServiceImpl implements ReturnService {

    private static final int MAX_EVIDENCE_FILES = 5;
    private static final long MAX_EVIDENCE_BYTES = 10L * 1024 * 1024;

    private final OrderRepository orderRepository;
    private final ReturnRequestRepository returnRequestRepository;
    private final UserRepository userRepository;
    private final StoreRepository storeRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final CloudinaryService cloudinaryService;
    private final OrderReturnFulfillmentContract fulfillmentContract;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;
    private final int returnWindowDays;

    @Autowired
    public ReturnServiceImpl(
            OrderRepository orderRepository,
            ReturnRequestRepository returnRequestRepository,
            UserRepository userRepository,
            StoreRepository storeRepository,
            WalletTransactionRepository walletTransactionRepository,
            CloudinaryService cloudinaryService,
            OrderReturnFulfillmentContract fulfillmentContract,
            ApplicationEventPublisher eventPublisher,
            Clock clock,
            @Value("${utecommerce.return.window-days:7}") int returnWindowDays) {
        this.orderRepository = orderRepository;
        this.returnRequestRepository = returnRequestRepository;
        this.userRepository = userRepository;
        this.storeRepository = storeRepository;
        this.walletTransactionRepository = walletTransactionRepository;
        this.cloudinaryService = cloudinaryService;
        this.fulfillmentContract = fulfillmentContract;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.returnWindowDays = returnWindowDays;
    }

    public ReturnServiceImpl(
            OrderRepository orderRepository,
            ReturnRequestRepository returnRequestRepository,
            UserRepository userRepository,
            CloudinaryService cloudinaryService,
            OrderReturnFulfillmentContract fulfillmentContract,
            ApplicationEventPublisher eventPublisher,
            Clock clock,
            int returnWindowDays) {
        this(orderRepository, returnRequestRepository, userRepository, null, null,
                cloudinaryService, fulfillmentContract, eventPublisher, clock, returnWindowDays);
    }

    @Override
    public int getReturnWindowDays() {
        return returnWindowDays;
    }

    @Override
    @Transactional
    public ReturnRequestResponse createReturn(
            Long userId,
            Long orderId,
            String reason,
            List<MultipartFile> evidenceFiles) {
        if (reason == null || reason.trim().length() < 10) {
            throw BusinessException.badRequest("Lý do đổi trả phải có ít nhất 10 ký tự.");
        }

        List<MultipartFile> validFiles = validateEvidenceFiles(evidenceFiles);

        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy đơn hàng."));

        if (order.getUser() == null || !order.getUser().getId().equals(userId)) {
            throw BusinessException.forbidden("Bạn không có quyền gửi yêu cầu đổi trả cho đơn hàng này.");
        }
        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw BusinessException.badRequest("Chỉ được yêu cầu đổi trả sau khi đơn hàng đã giao thành công (DELIVERED).");
        }

        LocalDateTime referenceTime = resolveReturnAnchorTime(order);
        LocalDateTime now = LocalDateTime.now(clock);
        if (referenceTime == null || now.isAfter(referenceTime.plusDays(returnWindowDays))) {
            throw BusinessException.badRequest(
                    "Đã quá thời hạn " + returnWindowDays + " ngày đổi trả kể từ khi đơn hàng được giao.");
        }

        if (returnRequestRepository.existsByOrderId(orderId)) {
            throw BusinessException.conflict("Đơn hàng này đã có yêu cầu đổi trả trước đó.");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy tài khoản người dùng."));

        List<CloudinaryUploadResult> uploadedResults = uploadEvidences(validFiles);

        ReturnRequest returnRequest = ReturnRequest.builder()
                .order(order)
                .user(user)
                .reason(reason.trim())
                .status(ReturnStatus.PENDING)
                .refundAmount(BigDecimal.ZERO)
                .build();

        for (CloudinaryUploadResult uploaded : uploadedResults) {
            returnRequest.addEvidence(ReturnEvidence.builder()
                    .cloudinaryPublicId(uploaded.publicId())
                    .secureUrl(uploaded.secureUrl())
                    .mediaType(uploaded.mediaType())
                    .build());
        }

        ReturnRequest saved = returnRequestRepository.saveAndFlush(returnRequest);
        fulfillmentContract.onReturnRequested(order.getId(), saved.getId(), userId);
        eventPublisher.publishEvent(new ReturnRequestedEvent(
                saved.getId(),
                order.getId(),
                order.getOrderCode(),
                user.getId(),
                now
        ));

        log.info("User {} submitted return request id={} for order {}", userId, saved.getId(), order.getOrderCode());
        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReturnRequestResponse> getMyReturns(Long userId) {
        return returnRequestRepository.findByUserIdWithDetails(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ReturnRequestResponse getMyReturnById(Long userId, Long returnId) {
        ReturnRequest request = returnRequestRepository.findByIdWithDetails(returnId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy yêu cầu đổi trả."));
        if (!request.getUser().getId().equals(userId)) {
            throw BusinessException.forbidden("Bạn không có quyền xem yêu cầu đổi trả này.");
        }
        return toResponse(request);
    }

    @Override
    @Transactional(readOnly = true)
    public ReturnRequestResponse getMyReturnByOrderId(Long userId, Long orderId) {
        ReturnRequest request = returnRequestRepository.findByOrderId(orderId)
                .orElseThrow(() -> BusinessException.notFound("Đơn hàng này chưa có yêu cầu đổi trả."));
        if (!request.getUser().getId().equals(userId)) {
            throw BusinessException.forbidden("Bạn không có quyền xem yêu cầu đổi trả này.");
        }
        return toResponse(request);
    }

    @Override
    @Transactional(readOnly = true)
    public List<EligibleReturnOrderDTO> getEligibleOrdersForReturn(Long userId) {
        List<Order> userOrders = orderRepository.findByUserIdOrderByCreatedAtDesc(userId);
        Set<Long> returnedOrderIds = new HashSet<>(returnRequestRepository.findReturnedOrderIdsByUserId(userId));
        LocalDateTime now = LocalDateTime.now(clock);

        List<EligibleReturnOrderDTO> eligible = new ArrayList<>();
        for (Order order : userOrders) {
            if (order.getStatus() != OrderStatus.DELIVERED || returnedOrderIds.contains(order.getId())) {
                continue;
            }
            LocalDateTime anchor = resolveReturnAnchorTime(order);
            if (anchor == null) {
                continue;
            }
            LocalDateTime deadline = anchor.plusDays(returnWindowDays);
            if (!now.isAfter(deadline)) {
                eligible.add(EligibleReturnOrderDTO.builder()
                        .orderId(order.getId())
                        .orderCode(order.getOrderCode())
                        .totalAmount(order.getTotalAmount())
                        .orderDate(order.getCreatedAt())
                        .returnDeadline(deadline)
                        .build());
            }
        }
        return eligible;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ReturnRequestResponse> getAdminReturns(ReturnStatus status, Pageable pageable) {
        return returnRequestRepository.findAdminReturns(status, pageable).map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ReturnRequestResponse> getVendorReturns(Long vendorUserId, ReturnStatus status, Pageable pageable) {
        return returnRequestRepository.findVendorReturns(vendorUserId, status, pageable).map(this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public ReturnRequestResponse getAdminReturnById(Long returnId) {
        ReturnRequest request = returnRequestRepository.findByIdWithDetails(returnId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy yêu cầu đổi trả."));
        return toResponse(request);
    }

    @Override
    @Transactional(readOnly = true)
    public ReturnStatisticsResponse getStatistics() {
        BigDecimal gross = returnRequestRepository.sumDeliveredOrdersGrossRevenue();
        if (gross == null) {
            gross = BigDecimal.ZERO;
        }
        BigDecimal refunded = returnRequestRepository.sumApprovedRefundAmount();
        if (refunded == null) {
            refunded = BigDecimal.ZERO;
        }
        BigDecimal net = gross.subtract(refunded);
        if (net.compareTo(BigDecimal.ZERO) < 0) {
            net = BigDecimal.ZERO;
        }
        long approved = returnRequestRepository.countByStatus(ReturnStatus.APPROVED);
        return ReturnStatisticsResponse.builder()
                .pendingCount(returnRequestRepository.countByStatus(ReturnStatus.PENDING))
                .approvedCount(approved)
                .rejectedCount(returnRequestRepository.countByStatus(ReturnStatus.REJECTED))
                .refundedOrderCount(approved)
                .totalRefundAmount(refunded)
                .grossRevenue(gross)
                .revenueAfterRefund(net)
                .build();
    }

    @Override
    @Transactional
    public ReturnRequestResponse approve(Long returnId, Long adminUserId, String adminNote) {
        ReturnRequest request = loadPendingReturn(returnId);
        User admin = adminUserId == null ? null : userRepository.findById(adminUserId).orElse(null);

        Order order = request.getOrder();
        User customer = request.getUser();
        BigDecimal refundAmount = order.getTotalAmount() == null ? BigDecimal.ZERO : order.getTotalAmount();
        LocalDateTime now = LocalDateTime.now(clock);

        request.setStatus(ReturnStatus.APPROVED);
        request.setRefundAmount(refundAmount);
        request.setDecisionNote(adminNote != null && !adminNote.isBlank()
                ? adminNote.trim()
                : "Yêu cầu đổi trả đã được chấp thuận và hoàn tiền về ví tài khoản.");
        request.setResolvedAt(now);
        request.setResolvedBy(admin);

        ReturnRequest saved = returnRequestRepository.saveAndFlush(request);

        // Credit refund to customer's internal wallet & record financial audit transaction
        BigDecimal currentUserBalance = customer.getWalletBalance() == null ? BigDecimal.ZERO : customer.getWalletBalance();
        BigDecimal newUserBalance = currentUserBalance.add(refundAmount);
        customer.setWalletBalance(newUserBalance);
        userRepository.save(customer);

        if (walletTransactionRepository != null && refundAmount.compareTo(BigDecimal.ZERO) > 0) {
            walletTransactionRepository.save(WalletTransaction.builder()
                    .user(customer)
                    .order(order)
                    .type(WalletTransactionType.RETURN_REFUND)
                    .amount(refundAmount)
                    .balanceAfter(newUserBalance)
                    .note("Hoàn tiền đơn hàng #" + order.getOrderCode())
                    .build());
        }

        // Reconcile store wallet if order belonged to a store and had settled net amount
        Store store = order.getStore();
        if (store != null && storeRepository != null && walletTransactionRepository != null) {
            BigDecimal storeReversal = order.getStoreNetAmount() != null && order.getStoreNetAmount().compareTo(BigDecimal.ZERO) > 0
                    ? order.getStoreNetAmount()
                    : refundAmount;
            BigDecimal currentStoreBalance = store.getWalletBalance() == null ? BigDecimal.ZERO : store.getWalletBalance();
            BigDecimal updatedStoreBalance = currentStoreBalance.subtract(storeReversal);
            if (updatedStoreBalance.compareTo(BigDecimal.ZERO) < 0) {
                updatedStoreBalance = BigDecimal.ZERO;
            }
            store.setWalletBalance(updatedStoreBalance);
            storeRepository.save(store);

            walletTransactionRepository.save(WalletTransaction.builder()
                    .store(store)
                    .order(order)
                    .type(WalletTransactionType.RETURN_REFUND)
                    .amount(storeReversal.negate())
                    .balanceAfter(updatedStoreBalance)
                    .note("Khấu trừ hoàn trả đơn #" + order.getOrderCode())
                    .build());
        }

        // Delegate Order/Stock side effects to M3 contract (M4 never mutates Order.status directly)
        fulfillmentContract.onReturnApproved(order.getId(), saved.getId(), refundAmount, adminUserId);

        eventPublisher.publishEvent(new ReturnDecisionEvent(
                saved.getId(),
                order.getId(),
                order.getOrderCode(),
                customer.getId(),
                true,
                refundAmount,
                saved.getDecisionNote(),
                now
        ));

        log.info("Admin {} approved return request id={} for order={} refund={}",
                adminUserId, returnId, order.getOrderCode(), refundAmount);
        return toResponse(saved);
    }

    @Override
    @Transactional
    public ReturnRequestResponse reject(Long returnId, Long adminUserId, String decisionNote) {
        if (decisionNote == null || decisionNote.isBlank()) {
            throw BusinessException.badRequest("Lý do từ chối không được để trống.");
        }
        ReturnRequest request = loadPendingReturn(returnId);
        User admin = adminUserId == null ? null : userRepository.findById(adminUserId).orElse(null);
        LocalDateTime now = LocalDateTime.now(clock);

        request.setStatus(ReturnStatus.REJECTED);
        request.setDecisionNote(decisionNote.trim());
        request.setRefundAmount(BigDecimal.ZERO);
        request.setResolvedAt(now);
        request.setResolvedBy(admin);

        ReturnRequest saved = returnRequestRepository.saveAndFlush(request);
        fulfillmentContract.onReturnRejected(
                request.getOrder().getId(), saved.getId(), adminUserId, saved.getDecisionNote());

        eventPublisher.publishEvent(new ReturnDecisionEvent(
                saved.getId(),
                request.getOrder().getId(),
                request.getOrder().getOrderCode(),
                request.getUser().getId(),
                false,
                BigDecimal.ZERO,
                saved.getDecisionNote(),
                now
        ));

        log.info("Admin {} rejected return request id={} for order={}",
                adminUserId, returnId, request.getOrder().getOrderCode());
        return toResponse(saved);
    }

    @Override
    @Transactional
    public ReturnRequestResponse approveByVendor(Long returnId, Long vendorUserId, String vendorNote) {
        requireVendorReturnAccess(returnId, vendorUserId);
        return approve(returnId, vendorUserId, vendorNote != null && !vendorNote.isBlank()
                ? vendorNote.trim()
                : "Shop đã chấp nhận yêu cầu đổi trả và hoàn tiền về ví khách hàng.");
    }

    @Override
    @Transactional
    public ReturnRequestResponse rejectByVendor(Long returnId, Long vendorUserId, String decisionNote) {
        requireVendorReturnAccess(returnId, vendorUserId);
        return reject(returnId, vendorUserId, decisionNote);
    }

    private void requireVendorReturnAccess(Long returnId, Long vendorUserId) {
        ReturnRequest request = loadPendingReturn(returnId);
        User actor = userRepository.findById(vendorUserId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy tài khoản người dùng."));
        boolean isAdmin = actor.getRole() == Role.ROLE_ADMIN || actor.getRole() == Role.ROLE_MANAGER;
        boolean isOwner = request.getOrder() != null
                && request.getOrder().getStore() != null
                && request.getOrder().getStore().getOwner() != null
                && request.getOrder().getStore().getOwner().getId().equals(vendorUserId);
        if (!isAdmin && !isOwner) {
            throw BusinessException.forbidden("Bạn chỉ có quyền xử lý yêu cầu đổi trả thuộc cửa hàng của mình.");
        }
    }

    private ReturnRequest loadPendingReturn(Long returnId) {
        ReturnRequest request = returnRequestRepository.findByIdWithDetails(returnId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy yêu cầu đổi trả."));
        if (request.getStatus() != ReturnStatus.PENDING) {
            throw BusinessException.badRequest("Yêu cầu đổi trả này đã được xử lý trước đó.");
        }
        return request;
    }

    private LocalDateTime resolveReturnAnchorTime(Order order) {
        return order.getUpdatedAt() != null ? order.getUpdatedAt() : order.getCreatedAt();
    }

    private List<MultipartFile> validateEvidenceFiles(List<MultipartFile> evidenceFiles) {
        if (evidenceFiles == null) {
            throw BusinessException.badRequest("Vui lòng đính kèm ít nhất 1 ảnh hoặc video minh chứng.");
        }
        List<MultipartFile> nonEmpty = evidenceFiles.stream()
                .filter(file -> file != null && !file.isEmpty())
                .toList();
        if (nonEmpty.isEmpty()) {
            throw BusinessException.badRequest("Vui lòng đính kèm ít nhất 1 ảnh hoặc video minh chứng.");
        }
        if (nonEmpty.size() > MAX_EVIDENCE_FILES) {
            throw BusinessException.badRequest("Chỉ được đính kèm tối đa " + MAX_EVIDENCE_FILES + " tệp minh chứng.");
        }
        for (MultipartFile file : nonEmpty) {
            String contentType = file.getContentType();
            if (contentType == null || (!contentType.toLowerCase().startsWith("image/")
                    && !contentType.toLowerCase().startsWith("video/"))) {
                throw BusinessException.badRequest("Minh chứng phải là hình ảnh hoặc video hợp lệ.");
            }
            if (file.getSize() > MAX_EVIDENCE_BYTES) {
                throw BusinessException.badRequest("Mỗi tệp minh chứng không được vượt quá 10MB.");
            }
        }
        return nonEmpty;
    }

    private List<CloudinaryUploadResult> uploadEvidences(List<MultipartFile> files) {
        List<CloudinaryUploadResult> results = new ArrayList<>();
        for (MultipartFile file : files) {
            try {
                results.add(cloudinaryService.uploadMediaAsset(file, "utecommerce/returns"));
            } catch (IOException | RuntimeException ex) {
                log.error("Failed to upload return evidence to Cloudinary", ex);
                throw BusinessException.badRequest("Tải minh chứng lên Cloudinary thất bại. Yêu cầu chưa được tạo.");
            }
        }
        return results;
    }

    private ReturnRequestResponse toResponse(ReturnRequest entity) {
        List<ReturnEvidenceResponse> evidences = entity.getEvidences() == null
                ? List.of()
                : entity.getEvidences().stream()
                .map(e -> ReturnEvidenceResponse.builder()
                        .id(e.getId())
                        .cloudinaryPublicId(e.getCloudinaryPublicId())
                        .secureUrl(e.getSecureUrl())
                        .mediaType(e.getMediaType())
                        .build())
                .toList();

        return ReturnRequestResponse.builder()
                .id(entity.getId())
                .orderId(entity.getOrder().getId())
                .orderCode(entity.getOrder().getOrderCode())
                .customerName(entity.getUser().getFullName())
                .customerEmail(entity.getUser().getEmail())
                .reason(entity.getReason())
                .status(entity.getStatus())
                .statusLabel(resolveStatusLabel(entity.getStatus()))
                .decisionNote(entity.getDecisionNote())
                .refundAmount(entity.getRefundAmount())
                .orderAmount(entity.getOrder().getTotalAmount())
                .orderCreatedAt(entity.getOrder().getCreatedAt())
                .createdAt(entity.getCreatedAt())
                .resolvedAt(entity.getResolvedAt())
                .resolvedByName(entity.getResolvedBy() != null ? entity.getResolvedBy().getFullName() : null)
                .evidences(evidences)
                .build();
    }

    private String resolveStatusLabel(ReturnStatus status) {
        return switch (status) {
            case PENDING -> "Chờ duyệt";
            case APPROVED -> "Đã duyệt hoàn";
            case REJECTED -> "Đã từ chối";
        };
    }
}
