package com.utecommerce.controller.api;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.chat.AiChatMessage;
import com.utecommerce.dto.chat.ChatMessageRequest;
import com.utecommerce.dto.common.ApiResponse;
import com.utecommerce.service.AiChatService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/** Chatbox AI, dùng được cả khi chưa đăng nhập. Hội thoại chỉ nằm trong phiên làm việc, không lưu DB. */
@RestController
@RequestMapping("/api/v1/chat/ai")
@RequiredArgsConstructor
public class AiChatApiController {

    private static final String SESSION_KEY = "aiChat";
    private static final int MAX_HISTORY = 12;
    private static final int MAX_PER_MINUTE = 10;

    private final AiChatService aiChatService;
    private final CurrentUserHelper currentUserHelper;

    private static final class AiChatSession implements Serializable {
        private final ArrayList<AiChatMessage> messages = new ArrayList<>();
        private final ArrayList<Long> recentRequests = new ArrayList<>();

        synchronized List<AiChatMessage> snapshot() {
            return List.copyOf(messages);
        }

        synchronized void registerRequest() {
            long now = System.currentTimeMillis();
            recentRequests.removeIf(time -> now - time > 60_000);
            if (recentRequests.size() >= MAX_PER_MINUTE) {
                throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS",
                        "Bạn hỏi hơi nhanh, vui lòng đợi một phút rồi hỏi tiếp.");
            }
            recentRequests.add(now);
        }

        synchronized void add(AiChatMessage question, AiChatMessage answer) {
            messages.add(question);
            messages.add(answer);
            while (messages.size() > MAX_HISTORY) {
                messages.subList(0, 2).clear();
            }
        }

        synchronized void clear() {
            messages.clear();
        }
    }

    @GetMapping
    public ApiResponse<List<AiChatMessage>> history(HttpSession session) {
        return ApiResponse.success(chatOf(session).snapshot());
    }

    @PostMapping
    public ApiResponse<AiChatMessage> ask(@Valid @RequestBody ChatMessageRequest request, HttpSession session) {
        AiChatSession chat = chatOf(session);
        chat.registerRequest();
        String question = request.content().trim();
        AiChatMessage answer = aiChatService.answer(chat.snapshot(), question,
                currentUserHelper.getCurrentUserIdOptional().orElse(null));
        chat.add(new AiChatMessage(true, question, List.of()), answer);
        return ApiResponse.success(answer);
    }

    @DeleteMapping
    public ApiResponse<Void> reset(HttpSession session) {
        chatOf(session).clear();
        return ApiResponse.success(null);
    }

    private static AiChatSession chatOf(HttpSession session) {
        synchronized (session) {
            AiChatSession chat = (AiChatSession) session.getAttribute(SESSION_KEY);
            if (chat == null) {
                chat = new AiChatSession();
                session.setAttribute(SESSION_KEY, chat);
            }
            return chat;
        }
    }
}
