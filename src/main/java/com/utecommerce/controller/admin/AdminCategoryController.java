package com.utecommerce.controller.admin;

import com.utecommerce.dto.product.CategoryDTO;
import com.utecommerce.dto.product.CategoryFormRequest;
import com.utecommerce.exception.BusinessException;
import com.utecommerce.service.CategoryService;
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

import java.util.List;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/admin/categories")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminCategoryController {

    private final CategoryService categoryService;

    @GetMapping
    public String listCategories(Model model) {
        model.addAttribute("categories", categoryService.getAllCategoriesForAdmin());
        model.addAttribute("activeNav", "categories");
        model.addAttribute("pageTitle", "Quản lý danh mục - UTECommerce Admin");
        return "admin/catalog/category-list";
    }

    @GetMapping("/new")
    public String showCreateForm(Model model) {
        model.addAttribute("categoryForm", new CategoryFormRequest());
        populateOptions(model, null, false);
        model.addAttribute("pageTitle", "Thêm danh mục mới - UTECommerce Admin");
        return "admin/catalog/category-form";
    }

    @PostMapping
    public String createCategory(
            @Valid @ModelAttribute("categoryForm") CategoryFormRequest form,
            BindingResult bindingResult,
            @RequestParam(value = "imageFile", required = false) MultipartFile imageFile,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            populateOptions(model, null, false);
            model.addAttribute("pageTitle", "Thêm danh mục mới - UTECommerce Admin");
            return "admin/catalog/category-form";
        }

        try {
            CategoryDTO created = categoryService.createCategory(form, imageFile);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã tạo danh mục \"" + created.getName() + "\" thành công!");
            return "redirect:/admin/categories";
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateOptions(model, null, false);
            model.addAttribute("pageTitle", "Thêm danh mục mới - UTECommerce Admin");
            return "admin/catalog/category-form";
        }
    }

    @GetMapping("/{id}/edit")
    public String showEditForm(@PathVariable Long id, Model model) {
        model.addAttribute("categoryForm", categoryService.getCategoryFormById(id));
        populateOptions(model, id, true);
        model.addAttribute("pageTitle", "Chỉnh sửa danh mục - UTECommerce Admin");
        return "admin/catalog/category-form";
    }

    @PostMapping("/{id}")
    public String updateCategory(
            @PathVariable Long id,
            @Valid @ModelAttribute("categoryForm") CategoryFormRequest form,
            BindingResult bindingResult,
            @RequestParam(value = "imageFile", required = false) MultipartFile imageFile,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        form.setId(id);
        if (bindingResult.hasErrors()) {
            populateOptions(model, id, true);
            model.addAttribute("pageTitle", "Chỉnh sửa danh mục - UTECommerce Admin");
            return "admin/catalog/category-form";
        }

        try {
            categoryService.updateCategory(id, form, imageFile);
            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật danh mục thành công!");
            return "redirect:/admin/categories";
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateOptions(model, id, true);
            model.addAttribute("pageTitle", "Chỉnh sửa danh mục - UTECommerce Admin");
            return "admin/catalog/category-form";
        }
    }

    @PostMapping("/{id}/delete")
    public String deleteCategory(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            categoryService.softDeleteCategory(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa mềm danh mục thành công!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/categories";
    }

    private void populateOptions(Model model, Long excludeId, boolean isEdit) {
        List<CategoryDTO> parentOptions = categoryService.getAllCategoriesForAdmin().stream()
                .filter(cat -> excludeId == null || !excludeId.equals(cat.getId()))
                .collect(Collectors.toList());
        model.addAttribute("parentCategories", parentOptions);
        model.addAttribute("isEdit", isEdit);
        model.addAttribute("activeNav", "categories");
    }
}
