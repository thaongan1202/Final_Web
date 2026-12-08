package com.utecommerce.controller.admin;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.notification.BroadcastNotificationRequest;
import com.utecommerce.dto.notification.NotificationResponse;
import com.utecommerce.service.NotificationService;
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

@Controller
@RequestMapping("/admin/notifications")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminNotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public String listAdminNotifications(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Model model) {
        Page<NotificationResponse> notifications = notificationService.getAdminNotifications(
                unreadOnly, PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 50))));

        model.addAttribute("notifications", notifications);
        model.addAttribute("unreadOnly", unreadOnly);
        model.addAttribute("unreadCount", notificationService.countUnreadAdminNotifications());
        if (!model.containsAttribute("broadcastForm")) {
            model.addAttribute("broadcastForm", new BroadcastNotificationRequest());
        }
        model.addAttribute("pageTitle", "Thông báo Vận hành - Admin");
        return "admin/notifications/index";
    }

    @PostMapping("/{id}/read")
    public String markAsRead(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            notificationService.markAdminNotificationAsRead(id);
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/notifications";
    }

    @PostMapping("/read-all")
    public String markAllAsRead(RedirectAttributes redirectAttributes) {
        notificationService.markAllAdminNotificationsAsRead();
        redirectAttributes.addFlashAttribute("successMessage", "Đã đánh dấu tất cả thông báo quản trị là đã đọc.");
        return "redirect:/admin/notifications";
    }

    @PostMapping("/broadcast")
    public String broadcast(
            @Valid @ModelAttribute("broadcastForm") BroadcastNotificationRequest form,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            String msg = bindingResult.getFieldError() != null
                    ? bindingResult.getFieldError().getDefaultMessage()
                    : "Nội dung thông báo không hợp lệ.";
            redirectAttributes.addFlashAttribute("errorMessage", msg);
            return "redirect:/admin/notifications";
        }

        try {
            notificationService.sendSystemAnnouncement(form.getTitle(), form.getMessage(), form.getTargetEmail());
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã gửi thông báo realtime thành công!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/notifications";
    }
}
