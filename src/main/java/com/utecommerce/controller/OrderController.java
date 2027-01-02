package com.utecommerce.controller;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.order.OrderTab;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.PaymentMethod;
import com.utecommerce.service.OrderService;
import com.utecommerce.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderController {

    static final String CHOOSE_OTHER_METHOD = "Bạn hãy chọn phương thức thanh toán khác bên dưới.";
    private static final int PAGE_SIZE = 10;

    private final OrderService orderService;
    private final PaymentService paymentService;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping
    public String myOrders(
            @RequestParam(defaultValue = "ALL") OrderTab tab,
            @RequestParam(defaultValue = "0") int page,
            Model model) {
        model.addAttribute("orderPage", orderService.getMyOrders(currentUserHelper.requireCurrentUserId(), tab,
                PageRequest.of(Math.max(0, page), PAGE_SIZE, Sort.by(Sort.Direction.DESC, "id"))));
        model.addAttribute("tabs", OrderTab.values());
        model.addAttribute("currentTab", tab);
        model.addAttribute("pageTitle", "Đơn mua của tôi - UTECommerce");
        return "client/orders";
    }

    @GetMapping("/{orderCode}")
    public String orderDetail(@PathVariable String orderCode, Model model) {
        Order order = orderService.getMyOrder(currentUserHelper.requireCurrentUserId(), orderCode);
        model.addAttribute("order", order);
        model.addAttribute("canPayOnline", paymentService.isAvailable(PaymentMethod.valueOf(order.getPaymentMethod())));
        model.addAttribute("switchMethods", paymentService.getSwitchableMethods(order));
        model.addAttribute("pageTitle", "Đơn hàng " + orderCode + " - UTECommerce");
        return "client/order-detail";
    }

    @PostMapping("/{orderCode}/cancel")
    public String cancel(
            @PathVariable String orderCode,
            @RequestParam(required = false) String reason,
            RedirectAttributes redirectAttributes) {
        Long userId = currentUserHelper.requireCurrentUserId();
        Order order = orderService.getMyOrder(userId, orderCode);
        try {
            orderService.cancelOrder(order.getId(), userId, reason);
            redirectAttributes.addFlashAttribute("successMessage", "Đã hủy đơn hàng " + orderCode + ".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/orders/" + orderCode;
    }

    /** Hủy nhanh tự động (trước khi bàn giao ĐVVC) hoặc gửi tối đa 1 lần yêu cầu hủy chờ duyệt 48h. */
    @PostMapping("/{orderCode}/cancel-request")
    public String requestCancel(
            @PathVariable String orderCode,
            @RequestParam(required = false) String reason,
            RedirectAttributes redirectAttributes) {
        Long userId = currentUserHelper.requireCurrentUserId();
        Order order = orderService.getMyOrder(userId, orderCode);
        try {
            OrderService.CancelOutcome outcome = orderService.requestOrderCancel(order.getId(), userId, reason);
            if (outcome == OrderService.CancelOutcome.CANCELLED_IMMEDIATELY) {
                redirectAttributes.addFlashAttribute("successMessage",
                        "Đơn hàng " + orderCode + " đã được hủy nhanh tự động (đã hoàn kho, voucher và tiền thanh toán nếu có).");
            } else {
                redirectAttributes.addFlashAttribute("successMessage",
                        "Đã gửi yêu cầu hủy đơn " + orderCode + ". Shop / Sàn sẽ phản hồi kết quả trong vòng 48 giờ.");
            }
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/orders/" + orderCode;
    }

    /** Khách tự xác nhận đã nhận được hàng khi đơn đang giao (SHIPPED -> DELIVERED). */
    @PostMapping("/{orderCode}/confirm-delivery")
    public String confirmDelivery(
            @PathVariable String orderCode,
            RedirectAttributes redirectAttributes) {
        Long userId = currentUserHelper.requireCurrentUserId();
        Order order = orderService.getMyOrder(userId, orderCode);
        try {
            orderService.confirmDeliveryByCustomer(order.getId(), userId);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Cảm ơn bạn đã xác nhận nhận hàng! Bạn có thể đánh giá sản phẩm ngay bây giờ.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/orders/" + orderCode;
    }

    /** Khách sửa địa chỉ / SĐT người nhận tối đa 1 lần khi đơn còn chờ xác nhận. */
    @PostMapping("/{orderCode}/address")
    public String updateAddress(
            @PathVariable String orderCode,
            @RequestParam String recipientName,
            @RequestParam String recipientPhone,
            @RequestParam String shippingAddress,
            RedirectAttributes redirectAttributes) {
        Long userId = currentUserHelper.requireCurrentUserId();
        Order order = orderService.getMyOrder(userId, orderCode);
        try {
            orderService.updateShippingAddress(order.getId(), userId, recipientName, recipientPhone, shippingAddress);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã cập nhật thông tin giao hàng cho đơn " + orderCode + " (lưu ý chỉ sửa được 1 lần).");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/orders/" + orderCode;
    }

    /** Mua lại các sản phẩm còn hàng của đơn cũ trong 1 click. */
    @PostMapping("/{orderCode}/reorder")
    public String reorder(
            @PathVariable String orderCode,
            RedirectAttributes redirectAttributes) {
        Long userId = currentUserHelper.requireCurrentUserId();
        Order order = orderService.getMyOrder(userId, orderCode);
        try {
            OrderService.ReorderResult res = orderService.reorderToCart(order.getId(), userId);
            String msg = res.skippedCount() > 0
                    ? "Đã thêm " + res.addedCount() + " sản phẩm vào giỏ hàng (" + res.skippedCount() + " món đã hết hàng hoặc ngừng bán)."
                    : "Đã thêm toàn bộ " + res.addedCount() + " sản phẩm từ đơn #" + orderCode + " vào giỏ hàng!";
            redirectAttributes.addFlashAttribute("successMessage", msg);
            return "redirect:/cart";
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/orders/" + orderCode;
        }
    }

    /** Thanh toán lại đơn online chưa trả tiền. */
    @PostMapping("/{orderCode}/pay")
    public String pay(@PathVariable String orderCode, HttpServletRequest request, RedirectAttributes redirectAttributes) {
        Long userId = currentUserHelper.requireCurrentUserId();
        Order order = orderService.getMyOrder(userId, orderCode);
        try {
            return "redirect:" + paymentService.startOnlinePayment(
                    userId, order.getOrderGroupCode(), PaymentController.clientIp(request));
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/orders/" + orderCode;
        }
    }

    /** Đổi phương thức khi thanh toán online không được: COD thì xong luôn, online thì chuyển sang cổng mới. */
    @PostMapping("/{orderCode}/payment-method")
    public String switchPaymentMethod(
            @PathVariable String orderCode,
            @RequestParam PaymentMethod method,
            HttpServletRequest request,
            RedirectAttributes redirectAttributes) {
        Long userId = currentUserHelper.requireCurrentUserId();
        Order order = orderService.getMyOrder(userId, orderCode);
        try {
            paymentService.switchPaymentMethod(userId, order.getOrderGroupCode(), method);
            if (method != PaymentMethod.COD) {
                return "redirect:" + paymentService.startOnlinePayment(
                        userId, order.getOrderGroupCode(), PaymentController.clientIp(request));
            }
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã đổi sang thanh toán khi nhận hàng (COD). Shop sẽ sớm xác nhận đơn của bạn.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/orders/" + orderCode;
    }
}
