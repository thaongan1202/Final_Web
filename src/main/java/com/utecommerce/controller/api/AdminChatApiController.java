package com.utecommerce.controller.api;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.dto.chat.ChatConversationDTO;
import com.utecommerce.dto.chat.ChatMessageDTO;
import com.utecommerce.dto.chat.ChatMessageRequest;
import com.utecommerce.dto.common.ApiResponse;
import com.utecommerce.service.SupportChatService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Phía nhân viên (Admin/Manager) của chat hỗ trợ. */
@RestController
@RequestMapping("/api/v1/admin/chat")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminChatApiController {

    private static final int INBOX_SIZE = 50;

    private final SupportChatService supportChatService;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping("/conversations")
    public ApiResponse<List<ChatConversationDTO>> conversations(@RequestParam(defaultValue = "0") int page) {
        return ApiResponse.success(supportChatService.getInbox(PageRequest.of(Math.max(0, page), INBOX_SIZE)).getContent());
    }

    @GetMapping("/unread-count")
    public ApiResponse<Map<String, Long>> unreadCount() {
        return ApiResponse.success(Map.of("unreadCount", supportChatService.countUnreadForStaff()));
    }

    @GetMapping("/conversations/{id}/messages")
    public ApiResponse<List<ChatMessageDTO>> messages(@PathVariable Long id, @RequestParam(defaultValue = "0") long afterId) {
        return ApiResponse.success(supportChatService.getConversationMessages(id, afterId));
    }

    @PostMapping("/conversations/{id}/messages")
    public ApiResponse<ChatMessageDTO> reply(@PathVariable Long id, @Valid @RequestBody ChatMessageRequest request) {
        return ApiResponse.success(supportChatService.replyFromStaff(id, currentUserHelper.requireCurrentUser(), request.content()));
    }

    @PostMapping("/conversations/{id}/read")
    public ApiResponse<Void> markRead(@PathVariable Long id) {
        supportChatService.markReadByStaff(id);
        return ApiResponse.success(null);
    }
}
