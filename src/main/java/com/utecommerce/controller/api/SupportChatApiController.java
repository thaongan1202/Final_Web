package com.utecommerce.controller.api;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.dto.chat.ChatMessageDTO;
import com.utecommerce.dto.chat.ChatMessageRequest;
import com.utecommerce.dto.common.ApiResponse;
import com.utecommerce.service.SupportChatService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Phía khách của chat với nhân viên; mỗi người chỉ thấy cuộc trò chuyện của chính mình. */
@RestController
@RequestMapping("/api/v1/chat/support")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
public class SupportChatApiController {

    private final SupportChatService supportChatService;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping("/messages")
    public ApiResponse<List<ChatMessageDTO>> messages(@RequestParam(defaultValue = "0") long afterId) {
        return ApiResponse.success(supportChatService.getCustomerMessages(currentUserHelper.requireCurrentUserId(), afterId));
    }

    @PostMapping("/messages")
    public ApiResponse<ChatMessageDTO> send(@Valid @RequestBody ChatMessageRequest request) {
        return ApiResponse.success(supportChatService.sendFromCustomer(currentUserHelper.requireCurrentUser(), request.content()));
    }

    @GetMapping("/unread-count")
    public ApiResponse<Map<String, Long>> unreadCount() {
        return ApiResponse.success(Map.of("unreadCount",
                supportChatService.countUnreadForCustomer(currentUserHelper.requireCurrentUserId())));
    }

    @PostMapping("/read")
    public ApiResponse<Void> markRead() {
        supportChatService.markReadByCustomer(currentUserHelper.requireCurrentUserId());
        return ApiResponse.success(null);
    }
}
