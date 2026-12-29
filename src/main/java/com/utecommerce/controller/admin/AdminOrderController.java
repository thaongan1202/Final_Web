package com.utecommerce.controller.admin;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/orders")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminOrderController {

    private final OrderService orderService;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping
    public String listOrders(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            Model model) {
        model.addAttribute("orderPage", orderService.searchOrders(status, keyword,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 50)), Sort.by(Sort.Direction.DESC, "id"))));
        model.addAttribute("statuses", OrderStatus.values());
        model.addAttribute("selectedStatus", status);
        model.addAttribute("orderKeyword", keyword);
        model.addAttribute("pageTitle", "Quản lý Đơn hàng - Admin");
        return "admin/orders/index";
    }

    @GetMapping("/{orderId}")
    public String orderDetail(@PathVariable Long orderId, Model model) {
        Order order = orderService.getOrderById(orderId);
        model.addAttribute("order", order);
        model.addAttribute("nextStatuses",
                orderService.getAllowedTransitions(order, currentUserHelper.requireCurrentUser()));
        model.addAttribute("shippers", orderService.getActiveShippers());
        model.addAttribute("pageTitle", "Đơn hàng " + order.getOrderCode() + " - Admin");
        return "admin/orders/detail";
    }

    @PostMapping("/{orderId}/status")
    public String updateStatus(
            @PathVariable Long orderId,
            @RequestParam OrderStatus status,
            @RequestParam(required = false) String note,
            RedirectAttributes redirectAttributes) {
        try {
            orderService.updateOrderStatus(orderId, status, currentUserHelper.requireCurrentUserId(), note);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật trạng thái đơn hàng.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/orders/" + orderId;
    }

    @PostMapping("/{orderId}/shipper")
    public String assignShipper(
            @PathVariable Long orderId,
            @RequestParam Long shipperId,
            RedirectAttributes redirectAttributes) {
        try {
            orderService.assignShipper(orderId, shipperId, currentUserHelper.requireCurrentUserId());
            redirectAttributes.addFlashAttribute("successMessage", "Đã phân công shipper.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/orders/" + orderId;
    }

    @PostMapping("/{orderId}/cancel-request")
    public String resolveCancelRequest(
            @PathVariable Long orderId,
            @RequestParam boolean approve,
            @RequestParam(required = false) String note,
            RedirectAttributes redirectAttributes) {
        try {
            orderService.resolveCancelRequest(orderId, currentUserHelper.requireCurrentUserId(), approve, note);
            redirectAttributes.addFlashAttribute("successMessage",
                    approve ? "Đã chấp nhận hủy đơn (đã hoàn kho, voucher và hoàn tiền nếu có)."
                            : "Đã từ chối yêu cầu hủy đơn. Đơn hàng tiếp tục giao bình thường.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/orders/" + orderId;
    }
}
