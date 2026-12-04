package com.utecommerce.controller;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.notification.NotificationResponse;
import com.utecommerce.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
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
@RequestMapping("/account/notifications")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping
    public String listNotifications(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            Model model) {
        Long userId = currentUserHelper.requireCurrentUserId();
        Page<NotificationResponse> notifications = notificationService.getUserNotifications(
                userId, unreadOnly, PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 50))));

        model.addAttribute("notifications", notifications);
        model.addAttribute("unreadOnly", unreadOnly);
        model.addAttribute("unreadCount", notificationService.countUnreadUserNotifications(userId));
        model.addAttribute("pageTitle", "Thông báo của tôi - UTECommerce");
        return "account/notifications";
    }

    @PostMapping("/{id}/read")
    public String markAsRead(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            Long userId = currentUserHelper.requireCurrentUserId();
            notificationService.markUserNotificationAsRead(id, userId);
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/account/notifications";
    }

    @PostMapping("/read-all")
    public String markAllAsRead(RedirectAttributes redirectAttributes) {
        Long userId = currentUserHelper.requireCurrentUserId();
        notificationService.markAllUserNotificationsAsRead(userId);
        redirectAttributes.addFlashAttribute("successMessage", "Đã đánh dấu tất cả thông báo là đã đọc.");
        return "redirect:/account/notifications";
    }
}
