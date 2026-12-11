package com.utecommerce.controller.admin;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.returns.ReturnRequestResponse;
import com.utecommerce.entity.ReturnStatus;
import com.utecommerce.service.ReturnService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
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
@RequestMapping("/admin/returns")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminReturnController {

    private final ReturnService returnService;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping
    public String listReturns(
            @RequestParam(required = false) ReturnStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            Model model) {
        Page<ReturnRequestResponse> returnPage = returnService.getAdminReturns(
                status, PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 50))));

        model.addAttribute("returnPage", returnPage);
        model.addAttribute("stats", returnService.getStatistics());
        model.addAttribute("selectedStatus", status);
        model.addAttribute("statuses", ReturnStatus.values());
        model.addAttribute("returnWindowDays", returnService.getReturnWindowDays());
        model.addAttribute("pageTitle", "Quản lý Yêu cầu Đổi trả - Admin");
        return "admin/returns/index";
    }

    @PostMapping("/{returnId}/approve")
    public String approve(
            @PathVariable Long returnId,
            @RequestParam(value = "decisionNote", required = false) String decisionNote,
            RedirectAttributes redirectAttributes) {
        try {
            Long adminId = currentUserHelper.requireCurrentUserId();
            returnService.approve(returnId, adminId, decisionNote);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã chấp thuận yêu cầu đổi trả #" + returnId + " và gửi thông báo tới khách hàng.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/returns";
    }

    @PostMapping("/{returnId}/reject")
    public String reject(
            @PathVariable Long returnId,
            @RequestParam("decisionNote") String decisionNote,
            RedirectAttributes redirectAttributes) {
        try {
            Long adminId = currentUserHelper.requireCurrentUserId();
            returnService.reject(returnId, adminId, decisionNote);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã từ chối yêu cầu đổi trả #" + returnId + " và thông báo cho khách hàng.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/returns";
    }
}
