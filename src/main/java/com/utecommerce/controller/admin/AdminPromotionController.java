package com.utecommerce.controller.admin;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.admin.PlatformPromotionRequest;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.Promotion;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.service.AdminMarketplaceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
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

import java.util.List;

@Controller
@RequestMapping("/admin/promotions")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminPromotionController {

    private final AdminMarketplaceService marketplaceService;
    private final ProductRepository productRepository;

    @GetMapping
    public String listPromotions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(required = false) Long editId,
            Model model) {
        Page<Promotion> promotionPage = marketplaceService.getPlatformPromotions(
                PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 50))));
        List<Product> selectableProducts = productRepository.findByDeletedAtIsNullOrderByNameAsc().stream()
                .filter(Product::isPubliclyVisible)
                .toList();

        model.addAttribute("promotionPage", promotionPage);
        model.addAttribute("selectableProducts", selectableProducts);
        model.addAttribute("discountTypes", Promotion.DiscountType.values());
        model.addAttribute("bannerThemes", Promotion.BannerTheme.values());
        model.addAttribute("now", java.time.LocalDateTime.now());
        if (editId != null) {
            try {
                Promotion existing = marketplaceService.getPlatformPromotionById(editId);
                List<Long> selectedProductIds = existing.getFeaturedProducts() == null
                        ? List.of()
                        : existing.getFeaturedProducts().stream().map(Product::getId).toList();
                model.addAttribute("editingPromotionId", existing.getId());
                model.addAttribute("promotionForm", PlatformPromotionRequest.builder()
                        .code(existing.getCode())
                        .title(existing.getTitle())
                        .discountType(existing.getDiscountType())
                        .percentValue(existing.getPercentValue())
                        .fixedAmount(existing.getFixedAmount())
                        .minOrderAmount(existing.getMinOrderAmount())
                        .maxDiscount(existing.getMaxDiscount())
                        .startsAt(existing.getStartsAt())
                        .endsAt(existing.getEndsAt())
                        .usageLimit(existing.getUsageLimit())
                        .active(existing.getActive())
                        .featuredOnHome(existing.getFeaturedOnHome())
                        .bannerSubtitle(existing.getBannerSubtitle())
                        .bannerTheme(existing.getBannerTheme() != null ? existing.getBannerTheme() : Promotion.BannerTheme.NEW_YEAR_BLUSH)
                        .featuredProductIds(selectedProductIds)
                        .build());
            } catch (BusinessException ex) {
                model.addAttribute("errorMessage", ex.getMessage());
            }
        }
        if (!model.containsAttribute("promotionForm")) {
            model.addAttribute("promotionForm", new PlatformPromotionRequest());
        }
        model.addAttribute("pageTitle", "Quản lý Khuyến mãi Toàn sàn & Banner Sự kiện - Admin");
        return "admin/promotions/index";
    }

    @PostMapping
    public String savePromotion(
            @RequestParam(required = false) Long id,
            @Valid @ModelAttribute("promotionForm") PlatformPromotionRequest form,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            String msg = bindingResult.getFieldError() != null
                    ? bindingResult.getFieldError().getDefaultMessage()
                    : "Thông tin chương trình khuyến mãi không hợp lệ.";
            redirectAttributes.addFlashAttribute("errorMessage", msg);
            return "redirect:/admin/promotions";
        }
        try {
            marketplaceService.savePlatformPromotion(id, form);
            redirectAttributes.addFlashAttribute("successMessage",
                    id == null ? "Đã tạo chương trình khuyến mãi sàn thành công!" : "Đã cập nhật chương trình khuyến mãi!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/promotions";
    }

    @PostMapping("/{id}/toggle")
    public String togglePromotion(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            marketplaceService.togglePlatformPromotion(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật trạng thái khuyến mãi.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/promotions";
    }

    @PostMapping("/{id}/toggle-banner")
    public String toggleHomeBanner(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            Promotion updated = marketplaceService.togglePromotionHomeBanner(id);
            redirectAttributes.addFlashAttribute("successMessage",
                    Boolean.TRUE.equals(updated.getFeaturedOnHome())
                            ? "Đã ghim chiến dịch [" + updated.getCode() + "] lên Banner Trang chủ!"
                            : "Đã gỡ chiến dịch [" + updated.getCode() + "] khỏi Banner Trang chủ.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/promotions";
    }
}
