package com.utecommerce.controller.admin;

import com.utecommerce.dto.product.ProductVariantDTO;
import com.utecommerce.exception.BusinessException;
import com.utecommerce.service.ProductVariantService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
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
@RequestMapping("/admin/inventory")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminInventoryController {

    private final ProductVariantService variantService;

    @GetMapping({"", "/low-stock"})
    public String lowStockView(
            @RequestParam(value = "threshold", defaultValue = "10") int threshold,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "pageSize", defaultValue = "15") int pageSize,
            Model model
    ) {
        int safeThreshold = Math.max(0, threshold);
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(pageSize, 1), 50));
        Page<ProductVariantDTO> variantPage = variantService.getLowStockVariants(safeThreshold, pageable);

        model.addAttribute("variants", variantPage.getContent());
        model.addAttribute("threshold", safeThreshold);
        model.addAttribute("currentPage", Math.max(0, page));
        model.addAttribute("totalPages", variantPage.getTotalPages());
        model.addAttribute("totalItems", variantPage.getTotalElements());
        model.addAttribute("activeNav", "inventory");
        model.addAttribute("pageTitle", "Cảnh báo tồn kho thấp - UTECommerce Admin");
        return "admin/catalog/low-stock";
    }

    @PostMapping("/variants/{variantId}/stock")
    public String updateStock(
            @PathVariable Long variantId,
            @RequestParam("stockQuantity") Integer stockQuantity,
            @RequestParam(value = "threshold", defaultValue = "10") int threshold,
            RedirectAttributes redirectAttributes
    ) {
        try {
            ProductVariantDTO updated = variantService.updateStock(variantId, stockQuantity);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã cập nhật tồn kho SKU " + updated.getSku() + " thành " + updated.getStockQuantity() + ".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/inventory/low-stock?threshold=" + Math.max(0, threshold);
    }
}
