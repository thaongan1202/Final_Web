package com.utecommerce.controller.admin;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.review.AdminReviewResponse;
import com.utecommerce.entity.ReviewStatus;
import com.utecommerce.service.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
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
@RequestMapping("/admin/reviews")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminReviewController {

    private final ReviewService reviewService;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping
    public String listReviews(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Integer rating,
            @RequestParam(required = false) ReviewStatus status,
            Model model) {
        Page<AdminReviewResponse> reviewPage = reviewService.getAdminReviews(page, size, productId, rating, status);

        model.addAttribute("reviewPage", reviewPage);
        model.addAttribute("reviewedProducts", reviewService.getReviewedProducts());
        model.addAttribute("selectedProductId", productId);
        model.addAttribute("selectedRating", rating);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("statuses", ReviewStatus.values());
        model.addAttribute("pageTitle", "Quản lý Đánh giá Sản phẩm - Admin");
        return "admin/reviews/index";
    }

    @PostMapping("/{reviewId}/status")
    public String updateStatus(
            @PathVariable Long reviewId,
            @RequestParam ReviewStatus status,
            RedirectAttributes redirectAttributes) {
        try {
            reviewService.updateReviewStatus(reviewId, status);
            String label = status == ReviewStatus.VISIBLE ? "hiển thị" : "ẩn";
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã chuyển trạng thái đánh giá #" + reviewId + " sang " + label + ".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/reviews";
    }

    @PostMapping("/{reviewId}/delete")
    public String deleteReview(@PathVariable Long reviewId, RedirectAttributes redirectAttributes) {
        try {
            reviewService.deleteAdminReview(reviewId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa đánh giá #" + reviewId + ".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/reviews";
    }

    @PostMapping("/{reviewId}/reply")
    public String replyReview(
            @PathVariable Long reviewId,
            @RequestParam("replyContent") String replyContent,
            RedirectAttributes redirectAttributes) {
        try {
            Long actorId = currentUserHelper.requireCurrentUserId();
            reviewService.replyToReview(reviewId, actorId, true, replyContent);
            redirectAttributes.addFlashAttribute("successMessage", "Đã lưu phản hồi cho đánh giá #" + reviewId + ".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/reviews";
    }
}
