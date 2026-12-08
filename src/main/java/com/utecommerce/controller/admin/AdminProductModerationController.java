package com.utecommerce.controller.admin;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.entity.Product;
import com.utecommerce.service.AdminMarketplaceService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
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
@RequestMapping("/admin/products")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminProductModerationController {

    private final AdminMarketplaceService marketplaceService;

    @GetMapping
    public String listProducts(
            @RequestParam(required = false) Long storeId,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Boolean approved,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            Model model) {
        Page<Product> productPage = marketplaceService.searchProducts(
                storeId, categoryId, approved, keyword,
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 50)),
                        Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))));

        model.addAttribute("productPage", productPage);
        model.addAttribute("stores", marketplaceService.getAllStores());
        model.addAttribute("categories", marketplaceService.getAllCategories());
        model.addAttribute("selectedStoreId", storeId);
        model.addAttribute("selectedCategoryId", categoryId);
        model.addAttribute("selectedApproved", approved);
        model.addAttribute("keyword", keyword);
        model.addAttribute("pageTitle", "Quản lý Sản phẩm theo Shop - Admin");
        return "admin/products/index";
    }

    @PostMapping("/{productId}/approval")
    public String updateApproval(
            @PathVariable Long productId,
            @RequestParam boolean approved,
            RedirectAttributes redirectAttributes) {
        try {
            Product updated = marketplaceService.updateProductApproval(productId, approved);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã " + (approved ? "duyệt mở bán" : "tạm khóa") + " sản phẩm \"" + updated.getName() + "\".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/products";
    }
}
