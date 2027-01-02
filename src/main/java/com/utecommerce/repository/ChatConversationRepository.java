package com.utecommerce.repository;

import com.utecommerce.dto.chat.ChatConversationDTO;
import com.utecommerce.entity.ChatConversation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ChatConversationRepository extends JpaRepository<ChatConversation, Long> {

    Optional<ChatConversation> findByCustomerId(Long customerId);

    @Query(value = "SELECT new com.utecommerce.dto.chat.ChatConversationDTO(c.id, u.fullName, u.email, " +
            "c.lastMessagePreview, c.lastMessageAt, " +
            "(SELECT COUNT(m) FROM ChatMessage m WHERE m.conversation = c AND m.fromStaff = false AND m.readAt IS NULL)) " +
            "FROM ChatConversation c JOIN c.customer u WHERE c.lastMessageAt IS NOT NULL " +
            "ORDER BY c.lastMessageAt DESC, c.id DESC",
            countQuery = "SELECT COUNT(c) FROM ChatConversation c WHERE c.lastMessageAt IS NOT NULL")
    Page<ChatConversationDTO> findInbox(Pageable pageable);
}
