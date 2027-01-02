package com.utecommerce.dto.chat;

import com.utecommerce.entity.ChatMessage;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatMessageRequest(
        @NotBlank(message = "Vui lòng nhập nội dung tin nhắn.")
        @Size(max = ChatMessage.MAX_LENGTH, message = "Tin nhắn tối đa 1000 ký tự.")
        String content) {
}
