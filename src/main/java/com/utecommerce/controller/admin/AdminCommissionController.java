package com.utecommerce.controller.admin;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.admin.CommissionRequest;
import com.utecommerce.service.AdminMarketplaceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/commissions")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminCommissionController {

    private final AdminMarketplaceService marketplaceService;

    @GetMapping
    public String listCommissions(Model model) {
        model.addAttribute("commissions", marketplaceService.getAllCommissions());
        if (!model.containsAttribute("commissionForm")) {
            model.addAttribute("commissionForm", new CommissionRequest());
        }
        model.addAttribute("pageTitle", "Quản lý Chiết khấu App cho Shop - Admin");
        return "admin/commissions/index";
    }

    @PostMapping
    public String saveCommission(
            @RequestParam(required = false) Long id,
            @Valid @ModelAttribute("commissionForm") CommissionRequest form,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            String msg = bindingResult.getFieldError() != null
                    ? bindingResult.getFieldError().getDefaultMessage()
                    : "Thông tin gói chiết khấu không hợp lệ.";
            redirectAttributes.addFlashAttribute("errorMessage", msg);
            return "redirect:/admin/commissions";
        }
        try {
            marketplaceService.saveCommission(id, form);
            redirectAttributes.addFlashAttribute("successMessage",
                    id == null ? "Đã tạo gói chiết khấu mới!" : "Đã cập nhật gói chiết khấu!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/commissions";
    }

    @PostMapping("/{id}/toggle")
    public String toggleCommission(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            marketplaceService.toggleCommission(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật trạng thái gói chiết khấu.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/commissions";
    }
}
