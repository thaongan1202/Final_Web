package com.utecommerce.dto.chat;

import java.io.Serializable;
import java.util.List;

/** Một lượt trong hội thoại với trợ lý AI, lưu trong phiên làm việc của khách. */
public record AiChatMessage(boolean fromUser, String content, List<ProductCard> products) implements Serializable {

    public record ProductCard(String name, String slug, String price, String imageUrl) implements Serializable {
    }
}
