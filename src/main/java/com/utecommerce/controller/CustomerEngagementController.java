package com.utecommerce.controller;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.service.CustomerEngagementService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
public class CustomerEngagementController {

    private final CustomerEngagementService engagementService;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping("/wishlist")
    public String wishlist(Model model) {
        Long userId = currentUserHelper.requireCurrentUserId();
        model.addAttribute("wishlistItems", engagementService.getUserWishlist(userId));
        model.addAttribute("followedStores", engagementService.getFollowedStores(userId));
        model.addAttribute("pageTitle", "Sản phẩm Yêu thích & Shop theo dõi - UTECommerce");
        return "account/wishlist";
    }

    @PostMapping("/wishlist/toggle/{productId}")
    public String toggleWishlist(
            @PathVariable Long productId,
            @RequestParam(required = false) String redirectUrl,
            RedirectAttributes redirectAttributes) {
        try {
            Long userId = currentUserHelper.requireCurrentUserId();
            boolean added = engagementService.toggleWishlist(userId, productId);
            redirectAttributes.addFlashAttribute("successMessage",
                    added ? "Đã thêm sản phẩm vào danh sách yêu thích." : "Đã bỏ yêu thích sản phẩm.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:" + safeRedirect(redirectUrl, "/wishlist");
    }

    @GetMapping("/account/viewed")
    public String viewedProducts(Model model) {
        Long userId = currentUserHelper.requireCurrentUserId();
        model.addAttribute("viewedItems", engagementService.getViewedProducts(userId));
        model.addAttribute("pageTitle", "Sản phẩm đã xem gần đây - UTECommerce");
        return "account/viewed";
    }

    @PostMapping("/stores/{storeId}/follow")
    public String toggleFollowStore(
            @PathVariable Long storeId,
            @RequestParam(required = false) String redirectUrl,
            RedirectAttributes redirectAttributes) {
        try {
            Long userId = currentUserHelper.requireCurrentUserId();
            boolean followed = engagementService.toggleStoreFollow(userId, storeId);
            redirectAttributes.addFlashAttribute("successMessage",
                    followed ? "Đã theo dõi cửa hàng thành công!" : "Đã hủy theo dõi cửa hàng.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:" + safeRedirect(redirectUrl, "/stores");
    }

    private String safeRedirect(String redirectUrl, String fallback) {
        if (redirectUrl != null && redirectUrl.startsWith("/") && !redirectUrl.startsWith("//")) {
            return redirectUrl;
        }
        return fallback;
    }
}
