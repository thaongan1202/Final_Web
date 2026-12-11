package com.utecommerce.controller.admin;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.admin.CategoryFormRequest;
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
@RequestMapping("/admin/categories")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminCategoryController {

    private final AdminMarketplaceService marketplaceService;

    @GetMapping
    public String listCategories(Model model) {
        model.addAttribute("categories", marketplaceService.getAllCategories());
        if (!model.containsAttribute("categoryForm")) {
            model.addAttribute("categoryForm", new CategoryFormRequest());
        }
        model.addAttribute("pageTitle", "Quản lý Danh mục Sản phẩm - Admin");
        return "admin/categories/index";
    }

    @PostMapping
    public String saveCategory(
            @RequestParam(required = false) Long id,
            @Valid @ModelAttribute("categoryForm") CategoryFormRequest form,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            String msg = bindingResult.getFieldError() != null
                    ? bindingResult.getFieldError().getDefaultMessage()
                    : "Thông tin danh mục không hợp lệ.";
            redirectAttributes.addFlashAttribute("errorMessage", msg);
            return "redirect:/admin/categories";
        }
        try {
            marketplaceService.saveCategory(id, form);
            redirectAttributes.addFlashAttribute("successMessage",
                    id == null ? "Đã tạo danh mục mới thành công!" : "Đã cập nhật danh mục thành công!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/categories";
    }

    @PostMapping("/{id}/toggle")
    public String toggleCategory(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            marketplaceService.toggleCategory(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật trạng thái hiển thị danh mục.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/categories";
    }

    @PostMapping("/{id}/delete")
    public String deleteCategory(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            marketplaceService.deleteCategory(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa danh mục thành công.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/categories";
    }
}
