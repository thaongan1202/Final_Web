package com.utecommerce.controller;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.shipper.ShipperTab;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.service.OrderService;
import com.utecommerce.service.ShipperService;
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
@RequestMapping("/shipper")
@PreAuthorize("hasAnyRole('SHIPPER', 'ADMIN')")
@RequiredArgsConstructor
public class ShipperController {

    private static final int PAGE_SIZE = 10;

    private final ShipperService shipperService;
    private final OrderService orderService;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping({"", "/"})
    public String home() {
        return "redirect:/shipper/orders";
    }

    @GetMapping("/orders")
    public String orders(
            @RequestParam(defaultValue = "ASSIGNED") ShipperTab tab,
            @RequestParam(defaultValue = "0") int page,
            Model model) {
        // Đơn chờ lấy: cũ trước để không bị bỏ quên; lịch sử: mới trước
        Sort sort = Sort.by(tab == ShipperTab.HISTORY ? Sort.Direction.DESC : Sort.Direction.ASC, "id");
        model.addAttribute("orderPage", shipperService.getOrders(
                currentUserHelper.requireCurrentUserId(), tab, PageRequest.of(Math.max(0, page), PAGE_SIZE, sort)));
        model.addAttribute("tabs", ShipperTab.values());
        model.addAttribute("currentTab", tab);
        model.addAttribute("pageTitle", "Đơn giao hàng - Shipper");
        return "shipper/orders";
    }

    @GetMapping("/statistics")
    public String statistics(Model model) {
        model.addAttribute("stats", shipperService.getStatistics(currentUserHelper.requireCurrentUserId()));
        model.addAttribute("pageTitle", "Thống kê giao hàng - Shipper");
        return "shipper/statistics";
    }

    @PostMapping("/orders/{orderId}/claim")
    public String claim(@PathVariable Long orderId, RedirectAttributes redirectAttributes) {
        try {
            shipperService.claimAndPickUp(orderId, currentUserHelper.requireCurrentUserId());
            redirectAttributes.addFlashAttribute("successMessage", "Đã nhận đơn và lấy hàng.");
            return "redirect:/shipper/orders?tab=DELIVERING";
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/shipper/orders?tab=POOL";
        }
    }

    @PostMapping("/orders/{orderId}/status")
    public String updateStatus(
            @PathVariable Long orderId,
            @RequestParam OrderStatus status,
            @RequestParam(required = false) String note,
            RedirectAttributes redirectAttributes) {
        try {
            orderService.updateOrderStatus(orderId, status, currentUserHelper.requireCurrentUserId(), note);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật đơn giao hàng.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/shipper/orders?tab=DELIVERING";
        }
        return "redirect:/shipper/orders?tab="
                + (status == OrderStatus.DELIVERED || status == OrderStatus.CANCELLED ? "HISTORY" : "DELIVERING");
    }

    @PostMapping("/orders/{orderId}/cancel-request")
    public String resolveCancelRequest(
            @PathVariable Long orderId,
            @RequestParam boolean approve,
            @RequestParam(required = false) String note,
            RedirectAttributes redirectAttributes) {
        try {
            orderService.resolveCancelRequest(orderId, currentUserHelper.requireCurrentUserId(), approve, note);
            redirectAttributes.addFlashAttribute("successMessage", approve
                    ? "Đã chấp nhận yêu cầu hủy đơn và hoàn hàng về Shop."
                    : "Đã từ chối yêu cầu hủy — đơn hàng tiếp tục giao bình thường.");
            return "redirect:/shipper/orders?tab=" + (approve ? "HISTORY" : "DELIVERING");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/shipper/orders?tab=DELIVERING";
        }
    }
}
