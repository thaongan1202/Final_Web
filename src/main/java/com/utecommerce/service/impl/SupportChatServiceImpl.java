package com.utecommerce.service.impl;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.chat.ChatConversationDTO;
import com.utecommerce.dto.chat.ChatMessageDTO;
import com.utecommerce.entity.ChatConversation;
import com.utecommerce.entity.ChatMessage;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.User;
import com.utecommerce.repository.ChatConversationRepository;
import com.utecommerce.repository.ChatMessageRepository;
import com.utecommerce.service.SupportChatService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class SupportChatServiceImpl implements SupportChatService {

    public static final String CUSTOMER_QUEUE = "/queue/chat";
    public static final String STAFF_TOPIC = "/topic/admin/chat";

    private static final int PAGE_SIZE = 50;
    private static final int MAX_MESSAGES_PER_MINUTE = 15;
    private static final int PREVIEW_LENGTH = 100;

    private final ChatConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate transactionTemplate;

    record ChatMessageSaved(ChatMessageDTO message, String customerEmail) {
    }

    @Override
    public ChatMessageDTO sendFromCustomer(User customer, String content) {
        if (customer.getRole() == Role.ROLE_ADMIN || customer.getRole() == Role.ROLE_MANAGER) {
            throw BusinessException.badRequest("Nhân viên trả lời khách tại trang Chat khách hàng.");
        }
        Long conversationId = findOrCreateConversation(customer);
        return transactionTemplate.execute(status -> {
            if (messageRepository.countByConversationIdAndFromStaffFalseAndCreatedAtAfter(
                    conversationId, LocalDateTime.now().minusMinutes(1)) >= MAX_MESSAGES_PER_MINUTE) {
                throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS",
                        "Bạn gửi tin hơi nhanh, vui lòng đợi một phút rồi gửi tiếp.");
            }
            return save(requireConversation(conversationId), customer, false, content);
        });
    }

    /** Hai tab cùng gửi tin đầu tiên: ràng buộc unique giữ một cuộc trò chuyện, tab thua dùng lại cuộc đã có. */
    private Long findOrCreateConversation(User customer) {
        return conversationRepository.findByCustomerId(customer.getId())
                .map(ChatConversation::getId)
                .orElseGet(() -> {
                    try {
                        return conversationRepository.saveAndFlush(
                                ChatConversation.builder().customer(customer).build()).getId();
                    } catch (DataIntegrityViolationException ex) {
                        return conversationRepository.findByCustomerId(customer.getId()).orElseThrow(() -> ex).getId();
                    }
                });
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChatMessageDTO> getCustomerMessages(Long customerId, long afterId) {
        return conversationRepository.findByCustomerId(customerId)
                .map(c -> latestMessages(c.getId(), afterId))
                .orElse(List.of());
    }

    @Override
    @Transactional(readOnly = true)
    public long countUnreadForCustomer(Long customerId) {
        return conversationRepository.findByCustomerId(customerId)
                .map(c -> messageRepository.countByConversationIdAndFromStaffAndReadAtIsNull(c.getId(), true))
                .orElse(0L);
    }

    @Override
    @Transactional
    public void markReadByCustomer(Long customerId) {
        conversationRepository.findByCustomerId(customerId)
                .ifPresent(c -> messageRepository.markRead(c.getId(), true, LocalDateTime.now()));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ChatConversationDTO> getInbox(Pageable pageable) {
        return conversationRepository.findInbox(pageable);
    }

    @Override
    @Transactional
    public ChatMessageDTO replyFromStaff(Long conversationId, User staff, String content) {
        return save(requireConversation(conversationId), staff, true, content);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChatMessageDTO> getConversationMessages(Long conversationId, long afterId) {
        requireConversation(conversationId);
        return latestMessages(conversationId, afterId);
    }

    @Override
    @Transactional(readOnly = true)
    public long countUnreadForStaff() {
        return messageRepository.countByFromStaffFalseAndReadAtIsNull();
    }

    @Override
    @Transactional
    public void markReadByStaff(Long conversationId) {
        messageRepository.markRead(conversationId, false, LocalDateTime.now());
    }

    private ChatConversation requireConversation(Long id) {
        return conversationRepository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy cuộc trò chuyện."));
    }

    private ChatMessageDTO save(ChatConversation conversation, User sender, boolean fromStaff, String content) {
        String text = content.trim();
        ChatMessage saved = messageRepository.saveAndFlush(ChatMessage.builder()
                .conversation(conversation).sender(sender).fromStaff(fromStaff).content(text).build());
        String preview = (fromStaff ? "Nhân viên: " : "") + text;
        conversation.setLastMessagePreview(preview.length() > PREVIEW_LENGTH
                ? preview.substring(0, PREVIEW_LENGTH) + "…" : preview);
        conversation.setLastMessageAt(saved.getCreatedAt());
        conversationRepository.save(conversation);

        ChatMessageDTO dto = ChatMessageDTO.from(saved);
        eventPublisher.publishEvent(new ChatMessageSaved(dto, conversation.getCustomer().getEmail()));
        return dto;
    }

    private List<ChatMessageDTO> latestMessages(Long conversationId, long afterId) {
        List<ChatMessage> newestFirst = new ArrayList<>(messageRepository
                .findByConversationIdAndIdGreaterThanOrderByIdDesc(conversationId, afterId, PageRequest.of(0, PAGE_SIZE)));
        Collections.reverse(newestFirst);
        return newestFirst.stream().map(ChatMessageDTO::from).toList();
    }

    /** Chỉ đẩy realtime sau khi tin nhắn đã lưu xong; lỗi đẩy không làm mất tin vì trình duyệt còn tải lại định kỳ. */
    @TransactionalEventListener
    public void pushAfterCommit(ChatMessageSaved event) {
        try {
            messagingTemplate.convertAndSendToUser(event.customerEmail(), CUSTOMER_QUEUE, event.message());
            messagingTemplate.convertAndSend(STAFF_TOPIC, event.message());
        } catch (RuntimeException ex) {
            log.warn("Không đẩy được tin chat id={}: {}", event.message().id(), ex.getMessage());
        }
    }
}
