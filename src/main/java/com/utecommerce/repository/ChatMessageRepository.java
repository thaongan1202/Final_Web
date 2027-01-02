package com.utecommerce.repository;

import com.utecommerce.entity.ChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    /** Các tin mới nhất có id lớn hơn afterId, sắp xếp mới trước cũ sau. */
    @EntityGraph(attributePaths = "sender")
    List<ChatMessage> findByConversationIdAndIdGreaterThanOrderByIdDesc(Long conversationId, Long afterId, Pageable pageable);

    long countByConversationIdAndFromStaffAndReadAtIsNull(Long conversationId, boolean fromStaff);

    long countByFromStaffFalseAndReadAtIsNull();

    long countByConversationIdAndFromStaffFalseAndCreatedAtAfter(Long conversationId, LocalDateTime after);

    @Modifying
    @Query("UPDATE ChatMessage m SET m.readAt = :now WHERE m.conversation.id = :conversationId " +
            "AND m.fromStaff = :fromStaff AND m.readAt IS NULL")
    int markRead(@Param("conversationId") Long conversationId, @Param("fromStaff") boolean fromStaff,
                 @Param("now") LocalDateTime now);
}
