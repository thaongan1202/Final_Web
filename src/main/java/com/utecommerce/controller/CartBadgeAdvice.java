package com.utecommerce.controller;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.service.CartService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Cung cấp số lượng trong giỏ cho biểu tượng giỏ hàng trên header. */
@ControllerAdvice(basePackages = "com.utecommerce.controller")
@RequiredArgsConstructor
public class CartBadgeAdvice {

    private final CartService cartService;
    private final CurrentUserHelper currentUserHelper;

    @ModelAttribute("cartItemCount")
    public Long cartItemCount(HttpServletRequest request) {
        if (request.getRequestURI().contains("/api/")) {
            return 0L;
        }
        return currentUserHelper.getCurrentUserIdOptional().map(cartService::countItems).orElse(0L);
    }
}
