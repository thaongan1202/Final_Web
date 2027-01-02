package com.utecommerce.service;

import com.utecommerce.dto.chat.ChatConversationDTO;
import com.utecommerce.dto.chat.ChatMessageDTO;
import com.utecommerce.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

/** Chat giữa khách và nhân viên sàn (Admin/Manager). */
public interface SupportChatService {

    ChatMessageDTO sendFromCustomer(User customer, String content);

    List<ChatMessageDTO> getCustomerMessages(Long customerId, long afterId);

    long countUnreadForCustomer(Long customerId);

    void markReadByCustomer(Long customerId);

    Page<ChatConversationDTO> getInbox(Pageable pageable);

    ChatMessageDTO replyFromStaff(Long conversationId, User staff, String content);

    List<ChatMessageDTO> getConversationMessages(Long conversationId, long afterId);

    long countUnreadForStaff();

    void markReadByStaff(Long conversationId);
}
