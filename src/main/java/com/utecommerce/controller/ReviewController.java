package com.utecommerce.controller;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.product.ProductDTO;
import com.utecommerce.dto.review.CreateReviewRequest;
import com.utecommerce.service.ProductService;
import com.utecommerce.service.ReviewService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequiredArgsConstructor
public class ReviewController {

    private final ReviewService reviewService;
    private final ProductService productService;
    private final CurrentUserHelper currentUserHelper;

    @PostMapping("/products/{slug}/reviews")
    @PreAuthorize("isAuthenticated()")
    public String submitProductReview(
            @PathVariable String slug,
            @Valid @ModelAttribute("reviewForm") CreateReviewRequest reviewRequest,
            BindingResult bindingResult,
            @RequestParam(value = "images", required = false) List<MultipartFile> images,
            RedirectAttributes redirectAttributes) {
        ProductDTO product = productService.getProductBySlug(slug).orElse(null);
        if (product == null) {
            redirectAttributes.addFlashAttribute("reviewError", "Không tìm thấy sản phẩm.");
            return "redirect:/products";
        }

        if (bindingResult.hasErrors()) {
            String message = bindingResult.getFieldError() != null
                    ? bindingResult.getFieldError().getDefaultMessage()
                    : "Thông tin đánh giá chưa hợp lệ.";
            redirectAttributes.addFlashAttribute("reviewError", message);
            return "redirect:/products/" + slug + "#reviews";
        }

        try {
            Long userId = currentUserHelper.requireCurrentUserId();
            reviewService.createProductReview(product.getId(), userId, reviewRequest, images);
            redirectAttributes.addFlashAttribute("reviewSuccess",
                    "Cảm ơn bạn đã gửi đánh giá! Đánh giá của bạn đã được hiển thị.");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("reviewError", ex.getMessage());
        }

        return "redirect:/products/" + slug + "#reviews";
    }

    @GetMapping("/account/reviews")
    @PreAuthorize("isAuthenticated()")
    public String myReviews(Model model) {
        Long userId = currentUserHelper.requireCurrentUserId();
        model.addAttribute("myReviews", reviewService.getMyReviews(userId));
        model.addAttribute("pendingItems", reviewService.getPendingReviewableItems(userId));
        model.addAttribute("pageTitle", "Đánh giá của tôi - UTECommerce");
        return "account/reviews";
    }

    @PostMapping("/vendor/reviews/{reviewId}/reply")
    @PreAuthorize("hasAnyRole('VENDOR', 'ADMIN', 'MANAGER')")
    public String vendorReplyReview(
            @PathVariable Long reviewId,
            @RequestParam("replyContent") String replyContent,
            @RequestParam(value = "redirectSlug", required = false) String redirectSlug,
            RedirectAttributes redirectAttributes) {
        try {
            var currentUser = currentUserHelper.requireCurrentUser();
            boolean isAdminOrManager = currentUser.getRole().name().equals("ROLE_ADMIN")
                    || currentUser.getRole().name().equals("ROLE_MANAGER");
            reviewService.replyToReview(reviewId, currentUser.getId(), isAdminOrManager, replyContent);
            redirectAttributes.addFlashAttribute("reviewSuccess", "Đã gửi phản hồi đánh giá thành công!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("reviewError", ex.getMessage());
        }
        return redirectSlug != null && !redirectSlug.isBlank()
                ? "redirect:/products/" + redirectSlug + "#reviews"
                : "redirect:/account/reviews";
    }
}
