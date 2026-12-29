package com.utecommerce.controller.admin;

import com.utecommerce.dto.product.BrandDTO;
import com.utecommerce.dto.product.BrandFormRequest;
import com.utecommerce.exception.BusinessException;
import com.utecommerce.service.BrandService;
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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/brands")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminBrandController {

    private final BrandService brandService;

    @GetMapping
    public String listBrands(Model model) {
        model.addAttribute("brands", brandService.getAllBrandsForAdmin());
        model.addAttribute("activeNav", "brands");
        model.addAttribute("pageTitle", "Quản lý thương hiệu - UTECommerce Admin");
        return "admin/catalog/brand-list";
    }

    @GetMapping("/new")
    public String showCreateForm(Model model) {
        model.addAttribute("brandForm", new BrandFormRequest());
        model.addAttribute("isEdit", false);
        model.addAttribute("activeNav", "brands");
        model.addAttribute("pageTitle", "Thêm thương hiệu mới - UTECommerce Admin");
        return "admin/catalog/brand-form";
    }

    @PostMapping
    public String createBrand(
            @Valid @ModelAttribute("brandForm") BrandFormRequest form,
            BindingResult bindingResult,
            @RequestParam(value = "logoFile", required = false) MultipartFile logoFile,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            model.addAttribute("isEdit", false);
            model.addAttribute("activeNav", "brands");
            model.addAttribute("pageTitle", "Thêm thương hiệu mới - UTECommerce Admin");
            return "admin/catalog/brand-form";
        }

        try {
            BrandDTO created = brandService.createBrand(form, logoFile);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã tạo thương hiệu \"" + created.getName() + "\" thành công!");
            return "redirect:/admin/brands";
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("isEdit", false);
            model.addAttribute("activeNav", "brands");
            model.addAttribute("pageTitle", "Thêm thương hiệu mới - UTECommerce Admin");
            return "admin/catalog/brand-form";
        }
    }

    @GetMapping("/{id}/edit")
    public String showEditForm(@PathVariable Long id, Model model) {
        model.addAttribute("brandForm", brandService.getBrandFormById(id));
        model.addAttribute("isEdit", true);
        model.addAttribute("activeNav", "brands");
        model.addAttribute("pageTitle", "Chỉnh sửa thương hiệu - UTECommerce Admin");
        return "admin/catalog/brand-form";
    }

    @PostMapping("/{id}")
    public String updateBrand(
            @PathVariable Long id,
            @Valid @ModelAttribute("brandForm") BrandFormRequest form,
            BindingResult bindingResult,
            @RequestParam(value = "logoFile", required = false) MultipartFile logoFile,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        form.setId(id);
        if (bindingResult.hasErrors()) {
            model.addAttribute("isEdit", true);
            model.addAttribute("activeNav", "brands");
            model.addAttribute("pageTitle", "Chỉnh sửa thương hiệu - UTECommerce Admin");
            return "admin/catalog/brand-form";
        }

        try {
            brandService.updateBrand(id, form, logoFile);
            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật thương hiệu thành công!");
            return "redirect:/admin/brands";
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            model.addAttribute("isEdit", true);
            model.addAttribute("activeNav", "brands");
            model.addAttribute("pageTitle", "Chỉnh sửa thương hiệu - UTECommerce Admin");
            return "admin/catalog/brand-form";
        }
    }

    @PostMapping("/{id}/delete")
    public String deleteBrand(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            brandService.softDeleteBrand(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa mềm thương hiệu thành công!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/brands";
    }
}
