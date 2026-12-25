package com.utecommerce.controller;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.order.OrderTab;
import com.utecommerce.entity.Order;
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
        model.addAttribute("order", orderService.getMyOrder(currentUserHelper.requireCurrentUserId(), orderCode));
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

    /** Thanh toán lại đơn VNPAY/MoMo chưa trả tiền. */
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
}
