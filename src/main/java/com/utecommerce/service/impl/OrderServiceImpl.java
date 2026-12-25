package com.utecommerce.service.impl;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.cart.CartItemDTO;
import com.utecommerce.dto.order.CheckoutQuoteDTO;
import com.utecommerce.dto.order.CheckoutQuoteDTO.StoreQuote;
import com.utecommerce.dto.order.CheckoutRequest;
import com.utecommerce.dto.order.OrderTab;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderItem;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.OrderStatusHistory;
import com.utecommerce.entity.PaymentMethod;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.Store;
import com.utecommerce.entity.User;
import com.utecommerce.event.OrderCreatedEvent;
import com.utecommerce.event.OrderStatusChangedEvent;
import com.utecommerce.exception.ResourceNotFoundException;
import com.utecommerce.repository.CartItemRepository;
import com.utecommerce.repository.CartRepository;
import com.utecommerce.repository.OrderItemRepository;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.ProductVariantRepository;
import com.utecommerce.repository.ShippingCarrierRepository;
import com.utecommerce.repository.StoreRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.CheckoutPricingService;
import com.utecommerce.service.OrderService;
import com.utecommerce.service.PaymentService;
import com.utecommerce.service.ProductVariantService;
import com.utecommerce.service.PromotionService;
import com.utecommerce.service.WalletService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Vòng đời đơn hàng. Mọi thay đổi trạng thái đều đi qua {@link #transition}, nơi duy nhất
 * trừ/hoàn kho, hoàn voucher, ghi nhận tiền và ghi timeline, nên mỗi việc chỉ xảy ra đúng một lần.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OrderServiceImpl implements OrderService {

    private static final Map<OrderStatus, Set<OrderStatus>> TRANSITIONS = Map.of(
            OrderStatus.PENDING_CONFIRMATION, EnumSet.of(OrderStatus.CONFIRMED, OrderStatus.CANCELLED),
            OrderStatus.CONFIRMED, EnumSet.of(OrderStatus.PROCESSING, OrderStatus.READY_FOR_PICKUP, OrderStatus.CANCELLED),
            OrderStatus.PROCESSING, EnumSet.of(OrderStatus.READY_FOR_PICKUP, OrderStatus.CANCELLED),
            OrderStatus.READY_FOR_PICKUP, EnumSet.of(OrderStatus.PICKED_UP, OrderStatus.CANCELLED),
            OrderStatus.PICKED_UP, EnumSet.of(OrderStatus.SHIPPED),
            // SHIPPED -> CANCELLED: giao thất bại, hàng quay về kho
            OrderStatus.SHIPPED, EnumSet.of(OrderStatus.DELIVERED, OrderStatus.CANCELLED));

    /** Các chặng thuộc về shipper, cần có shipper được gán. */
    private static final Set<OrderStatus> SHIPPER_TARGETS =
            EnumSet.of(OrderStatus.PICKED_UP, OrderStatus.SHIPPED, OrderStatus.DELIVERED);

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final UserRepository userRepository;
    private final StoreRepository storeRepository;
    private final ShippingCarrierRepository carrierRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductVariantService variantService;
    private final CheckoutPricingService pricingService;
    private final PromotionService promotionService;
    private final PaymentService paymentService;
    private final WalletService walletService;
    private final ApplicationEventPublisher eventPublisher;
    private final EntityManager entityManager;
    private final Clock clock;

    // ===================== Đặt hàng =====================

    @Override
    @Transactional
    public List<Order> placeOrder(Long userId, CheckoutRequest request) {
        cartRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> BusinessException.badRequest("Giỏ hàng của bạn đang trống."));
        if (!paymentService.isAvailable(request.getPaymentMethod())) {
            throw BusinessException.badRequest("Phương thức thanh toán " + request.getPaymentMethod() + " chưa sẵn sàng.");
        }

        CheckoutQuoteDTO quote = pricingService.quoteForOrder(userId, request);
        if (request.getExpectedTotal() != null && request.getExpectedTotal().compareTo(quote.getTotal()) != 0) {
            throw BusinessException.conflict("Giá hoặc ưu đãi vừa thay đổi. Vui lòng kiểm tra lại tổng tiền trước khi đặt hàng.");
        }

        consumeVouchers(quote);
        decrementStock(quote);

        String groupCode = newGroupCode();
        List<Order> orders = new ArrayList<>();
        for (StoreQuote storeQuote : quote.getStores()) {
            Order order = orderRepository.save(buildOrder(userId, request, quote, storeQuote, groupCode));
            paymentService.onOrderPlaced(order);
            orders.add(order);
        }
        cartItemRepository.deleteByCartUserId(userId);
        orderRepository.flush();

        LocalDateTime now = LocalDateTime.now(clock);
        orders.forEach(order -> eventPublisher.publishEvent(
                new OrderCreatedEvent(order.getId(), order.getOrderCode(), userId, now)));
        log.info("User {} placed {} order(s) in group {}", userId, orders.size(), groupCode);
        return orders;
    }

    private void consumeVouchers(CheckoutQuoteDTO quote) {
        if (quote.getPlatformVoucherCode() != null) {
            promotionService.consume(quote.getPlatformVoucherCode());
        }
        quote.getStores().stream()
                .map(StoreQuote::getShopVoucherCode)
                .filter(code -> code != null)
                .forEach(promotionService::consume);
    }

    /** Trừ kho theo thứ tự variantId tăng dần để hai đơn cùng lúc không khóa chéo nhau. */
    private void decrementStock(CheckoutQuoteDTO quote) {
        List<CartItemDTO> items = quote.getStores().stream()
                .flatMap(store -> store.getItems().stream())
                .sorted(Comparator.comparing(CartItemDTO::getVariantId))
                .toList();
        for (CartItemDTO item : items) {
            try {
                variantService.decrementStockAtomically(item.getVariantId(), item.getQuantity());
            } catch (com.utecommerce.exception.BusinessException ex) {
                throw BusinessException.conflict("Sản phẩm \"" + item.getProductName() + "\" ("
                        + item.getSize() + " / " + item.getColor() + ") vừa hết hàng hoặc không đủ số lượng.", ex);
            }
        }
    }

    private Order buildOrder(Long userId, CheckoutRequest request, CheckoutQuoteDTO quote,
                             StoreQuote storeQuote, String groupCode) {
        Store store = storeQuote.getStoreId() == null ? null
                : storeRepository.findByIdWithDetails(storeQuote.getStoreId()).orElseThrow();
        // Voucher Shop do Shop chịu nên trừ vào doanh thu Shop; voucher sàn do sàn chịu
        BigDecimal storeRevenue = storeQuote.getSubtotal().subtract(storeQuote.getShopDiscount());
        BigDecimal commission = store == null || store.getCommission() == null ? BigDecimal.ZERO
                : storeRevenue.multiply(store.getCommission().getRatePercent())
                        .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP);

        Order order = Order.builder()
                .orderCode(newOrderCode())
                .orderGroupCode(groupCode)
                .user(userRepository.getReferenceById(userId))
                .store(store)
                .shippingCarrier(carrierRepository.getReferenceById(quote.getCarrierId()))
                .paymentMethod(request.getPaymentMethod().name())
                .paymentStatus(PaymentServiceImpl.UNPAID)
                .subtotal(storeQuote.getSubtotal())
                .discountAmount(storeQuote.getDiscount())
                .shippingFee(storeQuote.getShippingFee())
                .shippingDiscount(storeQuote.getShippingDiscount())
                .totalAmount(storeQuote.getTotal())
                .commissionAmount(commission)
                .storeNetAmount(storeRevenue.subtract(commission))
                .shopVoucherCode(storeQuote.getShopVoucherCode())
                .platformVoucherCode(quote.getPlatformVoucherCode())
                .recipientName(request.getRecipientName().trim())
                .recipientPhone(request.getRecipientPhone().trim())
                .shippingAddress(request.getShippingAddress().trim())
                .orderNote(trimToNull(request.getNote()))
                .build();
        for (CartItemDTO item : storeQuote.getItems()) {
            order.getItems().add(OrderItem.builder()
                    .order(order)
                    .variant(variantRepository.getReferenceById(item.getVariantId()))
                    .skuSnapshot(item.getSku())
                    .productNameSnapshot(item.getProductName())
                    .sizeSnapshot(item.getSize())
                    .colorSnapshot(item.getColor())
                    .quantity(item.getQuantity())
                    .unitPrice(item.getUnitPrice())
                    .lineTotal(item.getSubtotal())
                    .build());
        }
        addHistory(order, null, OrderStatus.PENDING_CONFIRMATION, order.getUser(), "Khách đặt hàng");
        return order;
    }

    // ===================== Tra cứu =====================

    @Override
    @Transactional(readOnly = true)
    public Order getOrderByCode(String orderCode) {
        return orderRepository.findByOrderCode(orderCode)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng " + orderCode));
    }

    @Override
    @Transactional(readOnly = true)
    public Order getMyOrder(Long userId, String orderCode) {
        return orderRepository.findByOrderCodeAndUserId(orderCode, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng " + orderCode));
    }

    @Override
    @Transactional(readOnly = true)
    public Order getOrderById(Long orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng."));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Order> getOrdersByUserId(Long userId) {
        return orderRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Order> getMyOrders(Long userId, OrderTab tab, Pageable pageable) {
        return orderRepository.findByUserIdAndStatusIn(userId, tab.getStatuses(), pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Order> getAllOrders(OrderStatus status, Pageable pageable) {
        return searchOrders(status, null, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Order> searchOrders(OrderStatus status, String keyword, Pageable pageable) {
        return orderRepository.searchAdminOrders(status, trimToNull(keyword), pageable);
    }

    // ===================== Đổi trạng thái =====================

    @Override
    @Transactional
    public Order updateOrderStatus(Long orderId, OrderStatus newStatus, Long actorUserId, String note) {
        Order order = lockOrder(orderId);
        User actor = requireUser(actorUserId);
        requireCanManage(order, actor);
        if (!TRANSITIONS.getOrDefault(order.getStatus(), Set.of()).contains(newStatus)) {
            throw BusinessException.conflict("Đơn hàng vừa đổi trạng thái hoặc không thể chuyển sang bước này. Vui lòng tải lại trang.");
        }
        if (!getAllowedTransitions(order, actor).contains(newStatus)) {
            throw BusinessException.forbidden("Bạn không thể thực hiện bước này với đơn hàng.");
        }
        if (newStatus == OrderStatus.CANCELLED && trimToNull(note) == null) {
            throw BusinessException.badRequest("Vui lòng nhập lý do hủy đơn.");
        }
        return transition(order, newStatus, actor, note);
    }

    @Override
    public List<OrderStatus> getAllowedTransitions(Order order, User actor) {
        return TRANSITIONS.getOrDefault(order.getStatus(), Set.of()).stream()
                .filter(to -> isAllowedFor(order, to, actor))
                .toList();
    }

    private boolean isAllowedFor(Order order, OrderStatus to, User actor) {
        if (to == OrderStatus.CONFIRMED && isOnline(order) && !PaymentServiceImpl.PAID.equals(order.getPaymentStatus())) {
            return false;
        }
        if (SHIPPER_TARGETS.contains(to) && order.getShipper() == null) {
            return false;
        }
        boolean withShipper = order.getStatus() == OrderStatus.PICKED_UP || order.getStatus() == OrderStatus.SHIPPED;
        if (isPlatformStaff(actor)) {
            return true;
        }
        if (isAssignedShipper(order, actor) && (SHIPPER_TARGETS.contains(to) || withShipper)) {
            return true;
        }
        return isStoreOwner(order, actor) && !SHIPPER_TARGETS.contains(to) && !withShipper;
    }

    @Override
    @Transactional
    public void cancelOrder(Long orderId, Long userId, String reason) {
        Order order = lockOrder(orderId);
        if (!order.getUser().getId().equals(userId)) {
            throw BusinessException.forbidden("Bạn không có quyền hủy đơn hàng này.");
        }
        if (order.getStatus() != OrderStatus.PENDING_CONFIRMATION) {
            throw BusinessException.badRequest("Chỉ có thể hủy đơn khi đơn đang chờ xác nhận.");
        }
        String note = trimToNull(reason);
        transition(order, OrderStatus.CANCELLED, order.getUser(), note != null ? note : "Khách hủy đơn");
    }

    @Override
    @Transactional
    public void cancelIfStillUnpaid(Long orderId) {
        Order order = lockOrder(orderId);
        if (order.getStatus() == OrderStatus.PENDING_CONFIRMATION && isOnline(order)
                && PaymentServiceImpl.UNPAID.equals(order.getPaymentStatus())) {
            transition(order, OrderStatus.CANCELLED, null, "Hệ thống tự hủy do quá hạn thanh toán");
        }
    }

    @Override
    @Transactional
    public void completeReturn(Long orderId, Long actorUserId) {
        Order order = lockOrder(orderId);
        if (order.getStatus() == OrderStatus.RETURNED) {
            return;
        }
        if (order.getStatus() != OrderStatus.DELIVERED && order.getStatus() != OrderStatus.RETURN_REQUESTED) {
            throw BusinessException.conflict("Đơn hàng chưa giao thành công nên không thể trả hàng.");
        }
        User actor = actorUserId == null ? null : userRepository.findById(actorUserId).orElse(null);
        transition(order, OrderStatus.RETURNED, actor, "Duyệt trả hàng, hoàn tiền về ví");
    }

    @Override
    @Transactional
    public void assignShipper(Long orderId, Long shipperId, Long actorUserId) {
        Order order = lockOrder(orderId);
        User actor = requireUser(actorUserId);
        if (!isPlatformStaff(actor) && !isStoreOwner(order, actor)) {
            throw BusinessException.forbidden("Bạn không có quyền phân công shipper cho đơn này.");
        }
        if (!EnumSet.of(OrderStatus.CONFIRMED, OrderStatus.PROCESSING, OrderStatus.READY_FOR_PICKUP)
                .contains(order.getStatus())) {
            throw BusinessException.badRequest("Chỉ phân công shipper cho đơn đã xác nhận và chưa được lấy hàng.");
        }
        User shipper = requireUser(shipperId);
        if (shipper.getRole() != Role.ROLE_SHIPPER || !Boolean.TRUE.equals(shipper.getActive())) {
            throw BusinessException.badRequest("Tài khoản được chọn không phải shipper đang hoạt động.");
        }
        order.setShipper(shipper);
        addHistory(order, order.getStatus(), order.getStatus(), actor, "Phân công shipper " + shipper.getFullName());
        orderRepository.saveAndFlush(order);
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> getActiveShippers() {
        return userRepository.searchAdminUsers(null, Role.ROLE_SHIPPER, true, PageRequest.of(0, 100)).getContent();
    }

    private Order transition(Order order, OrderStatus to, User actor, String note) {
        OrderStatus from = order.getStatus();
        order.setStatus(to);
        addHistory(order, from, to, actor, note);

        switch (to) {
            case DELIVERED -> {
                paymentService.onOrderDelivered(order);
                walletService.settleToStore(order);
                order.getItems().stream().filter(item -> item.getVariant() != null).forEach(item ->
                        orderItemRepository.increaseSoldCount(
                                item.getVariant().getProduct().getId(), item.getQuantity()));
            }
            case CANCELLED -> {
                paymentService.onOrderCancelled(order);
                releaseVouchers(order);
                if (from != OrderStatus.SHIPPED) {
                    // Hủy trước khi lấy hàng thì không tính vào thống kê giao thất bại của shipper
                    order.setShipper(null);
                }
            }
            case RETURNED -> paymentService.onOrderReturned(order);
            default -> { }
        }
        Order saved = orderRepository.saveAndFlush(order);

        // Hoàn kho làm sau cùng vì câu UPDATE của M2 sẽ clear persistence context
        if (to == OrderStatus.CANCELLED || to == OrderStatus.RETURNED) {
            restoreStock(saved);
        }
        eventPublisher.publishEvent(new OrderStatusChangedEvent(saved.getId(), saved.getOrderCode(),
                saved.getUser().getId(), from, to, LocalDateTime.now(clock)));
        log.info("Order {} changed {} -> {} by {}", saved.getOrderCode(), from, to,
                actor == null ? "system" : actor.getId());
        return saved;
    }

    private void restoreStock(Order order) {
        Map<Long, Integer> quantities = new TreeMap<>();
        order.getItems().stream().filter(item -> item.getVariant() != null)
                .forEach(item -> quantities.merge(item.getVariant().getId(), item.getQuantity(), Integer::sum));
        quantities.forEach(variantService::restoreStockAtomically);
    }

    /** Voucher sàn dùng chung cho cả nhóm đơn nên chỉ trả lại lượt khi đơn cuối cùng của nhóm bị hủy. */
    private void releaseVouchers(Order order) {
        if (order.getShopVoucherCode() != null) {
            promotionService.release(order.getShopVoucherCode());
        }
        if (order.getPlatformVoucherCode() != null) {
            boolean usedByOthers = orderRepository.findByOrderGroupCodeOrderById(order.getOrderGroupCode()).stream()
                    .anyMatch(o -> !o.getId().equals(order.getId()) && o.getStatus() != OrderStatus.CANCELLED);
            if (!usedByOthers) {
                promotionService.release(order.getPlatformVoucherCode());
            }
        }
    }

    // ===================== Tiện ích =====================

    /** Khóa dòng và đọc lại trạng thái mới nhất, để hai người thao tác cùng lúc không hoàn kho hai lần. */
    private Order lockOrder(Long orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy đơn hàng."));
        entityManager.refresh(order);
        return order;
    }

    private void requireCanManage(Order order, User actor) {
        if (!isPlatformStaff(actor) && !isStoreOwner(order, actor) && !isAssignedShipper(order, actor)) {
            throw BusinessException.forbidden("Bạn không có quyền xử lý đơn hàng này.");
        }
    }

    private User requireUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy tài khoản."));
    }

    private static boolean isPlatformStaff(User user) {
        return user.getRole() == Role.ROLE_ADMIN || user.getRole() == Role.ROLE_MANAGER;
    }

    private static boolean isStoreOwner(Order order, User user) {
        return order.getStore() != null && order.getStore().getOwner().getId().equals(user.getId());
    }

    private static boolean isAssignedShipper(Order order, User user) {
        return user.getRole() == Role.ROLE_SHIPPER && order.getShipper() != null
                && order.getShipper().getId().equals(user.getId());
    }

    private static boolean isOnline(Order order) {
        return !PaymentMethod.COD.name().equals(order.getPaymentMethod());
    }

    private static void addHistory(Order order, OrderStatus from, OrderStatus to, User actor, String note) {
        String cleanNote = trimToNull(note);
        order.getStatusHistory().add(OrderStatusHistory.builder()
                .order(order)
                .fromStatus(from)
                .toStatus(to)
                .actor(actor)
                .note(cleanNote != null && cleanNote.length() > 500 ? cleanNote.substring(0, 500) : cleanNote)
                .build());
    }

    private String newOrderCode() {
        String code;
        do {
            code = "UTE" + LocalDateTime.now(clock).format(DateTimeFormatter.ofPattern("yyMMdd")) + randomText(6);
        } while (orderRepository.existsByOrderCode(code));
        return code;
    }

    private String newGroupCode() {
        return "GRP" + LocalDateTime.now(clock).format(DateTimeFormatter.ofPattern("yyMMddHHmmss")) + randomText(6);
    }

    private static String randomText(int length) {
        StringBuilder text = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            text.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
        }
        return text.toString();
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
