package com.utecommerce.controller;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.service.CartService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.function.Consumer;

@Controller
@RequestMapping("/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping
    public String viewCart(Model model) {
        model.addAttribute("cart", cartService.getCartByUserId(currentUserHelper.requireCurrentUserId()));
        model.addAttribute("pageTitle", "Giỏ hàng - UTECommerce");
        return "client/cart";
    }

    @GetMapping("/add")
    public String redirectGetAdd() {
        return "redirect:/cart";
    }

    @PostMapping("/add")
    public String addToCart(
            @RequestParam(required = false) Long variantId,
            @RequestParam(defaultValue = "1") Integer quantity,
            @RequestParam(defaultValue = "false") boolean buyNow,
            RedirectAttributes redirectAttributes) {
        try {
            if (variantId == null) {
                throw BusinessException.badRequest("Vui lòng chọn size và màu sản phẩm.");
            }
            cartService.addToCart(currentUserHelper.requireCurrentUserId(), variantId, quantity);
            if (!buyNow) {
                redirectAttributes.addFlashAttribute("successMessage", "Đã thêm sản phẩm vào giỏ hàng.");
                return "redirect:/cart";
            }
            return "redirect:/checkout";
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/cart";
        }
    }

    @PostMapping("/items/{itemId}/quantity")
    public String updateQuantity(
            @PathVariable Long itemId,
            @RequestParam(required = false) Integer quantity,
            RedirectAttributes redirectAttributes) {
        return change(redirectAttributes, null, userId -> cartService.updateQuantity(userId, itemId, quantity));
    }

    @PostMapping("/items/{itemId}/remove")
    public String removeItem(@PathVariable Long itemId, RedirectAttributes redirectAttributes) {
        return change(redirectAttributes, "Đã xóa sản phẩm khỏi giỏ hàng.",
                userId -> cartService.removeFromCart(userId, itemId));
    }

    @PostMapping("/clear")
    public String clearCart(RedirectAttributes redirectAttributes) {
        return change(redirectAttributes, "Đã xóa toàn bộ giỏ hàng.", cartService::clearCart);
    }

    private String change(RedirectAttributes redirectAttributes, String successMessage,
                          Consumer<Long> action) {
        try {
            action.accept(currentUserHelper.requireCurrentUserId());
            if (successMessage != null) {
                redirectAttributes.addFlashAttribute("successMessage", successMessage);
            }
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/cart";
    }
}
