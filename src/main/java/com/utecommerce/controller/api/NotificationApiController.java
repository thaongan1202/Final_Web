package com.utecommerce.controller.api;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.dto.common.ApiResponse;
import com.utecommerce.dto.notification.NotificationResponse;
import com.utecommerce.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class NotificationApiController {

    private final NotificationService notificationService;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping
    public ResponseEntity<ApiResponse<Page<NotificationResponse>>> list(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Long userId = currentUserHelper.requireCurrentUserId();
        Page<NotificationResponse> result = notificationService.getUserNotifications(
                userId, unreadOnly, PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 50))));
        return ResponseEntity.ok(ApiResponse.success("Lấy danh sách thông báo thành công", result));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<Map<String, Long>>> unreadCount() {
        Long userId = currentUserHelper.requireCurrentUserId();
        long count = notificationService.countUnreadUserNotifications(userId);
        return ResponseEntity.ok(ApiResponse.success(Map.of("unreadCount", count)));
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<ApiResponse<NotificationResponse>> markAsRead(@PathVariable Long id) {
        Long userId = currentUserHelper.requireCurrentUserId();
        return ResponseEntity.ok(ApiResponse.success(
                "Đã đánh dấu đã đọc",
                notificationService.markUserNotificationAsRead(id, userId)));
    }

    @PostMapping("/read-all")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> markAllAsRead() {
        Long userId = currentUserHelper.requireCurrentUserId();
        int updated = notificationService.markAllUserNotificationsAsRead(userId);
        return ResponseEntity.ok(ApiResponse.success("Đã đánh dấu tất cả đã đọc", Map.of("updated", updated)));
    }
}
