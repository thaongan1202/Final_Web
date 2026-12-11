package com.utecommerce.controller.admin;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.admin.ShippingCarrierRequest;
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
@RequestMapping("/admin/carriers")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminCarrierController {

    private final AdminMarketplaceService marketplaceService;

    @GetMapping
    public String listCarriers(Model model) {
        model.addAttribute("carriers", marketplaceService.getAllCarriers());
        if (!model.containsAttribute("carrierForm")) {
            model.addAttribute("carrierForm", new ShippingCarrierRequest());
        }
        model.addAttribute("pageTitle", "Quản lý Nhà vận chuyển & Phí ship - Admin");
        return "admin/carriers/index";
    }

    @PostMapping
    public String saveCarrier(
            @RequestParam(required = false) Long id,
            @Valid @ModelAttribute("carrierForm") ShippingCarrierRequest form,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            String msg = bindingResult.getFieldError() != null
                    ? bindingResult.getFieldError().getDefaultMessage()
                    : "Thông tin nhà vận chuyển không hợp lệ.";
            redirectAttributes.addFlashAttribute("errorMessage", msg);
            return "redirect:/admin/carriers";
        }
        try {
            marketplaceService.saveCarrier(id, form);
            redirectAttributes.addFlashAttribute("successMessage",
                    id == null ? "Đã thêm nhà vận chuyển mới!" : "Đã cập nhật nhà vận chuyển!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/carriers";
    }

    @PostMapping("/{id}/toggle")
    public String toggleCarrier(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            marketplaceService.toggleCarrier(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật trạng thái hoạt động nhà vận chuyển.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/carriers";
    }
}
