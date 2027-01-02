package com.utecommerce.service;

import com.utecommerce.dto.chat.AiChatMessage;

import java.util.List;
import java.util.Optional;

/** Mô hình ngôn ngữ đứng sau chatbox AI. */
public interface AiChatClient {

    /** false khi chưa cấu hình khóa API. */
    boolean isConfigured();

    /** Trả về rỗng khi gọi lỗi, hết lượt trong ngày hoặc đang quá tải; nơi gọi tự dùng câu trả lời nội bộ. */
    Optional<String> complete(String systemPrompt, List<AiChatMessage> history, String userMessage);
}
