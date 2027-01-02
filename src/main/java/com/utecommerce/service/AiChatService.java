package com.utecommerce.service;

import com.utecommerce.dto.chat.AiChatMessage;

import java.util.List;

public interface AiChatService {

    /** @param userId null khi khách chưa đăng nhập */
    AiChatMessage answer(List<AiChatMessage> history, String question, Long userId);
}
