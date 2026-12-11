package com.utecommerce.repository;

import com.utecommerce.entity.Notification;
import com.utecommerce.entity.NotificationAudience;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    Page<Notification> findByUserIdAndAudienceOrderByCreatedAtDescIdDesc(
            Long userId, NotificationAudience audience, Pageable pageable);

    Page<Notification> findByUserIdAndAudienceAndReadAtIsNullOrderByCreatedAtDescIdDesc(
            Long userId, NotificationAudience audience, Pageable pageable);

    long countByUserIdAndAudienceAndReadAtIsNull(Long userId, NotificationAudience audience);

    Page<Notification> findByAudienceOrderByCreatedAtDescIdDesc(
            NotificationAudience audience, Pageable pageable);

    Page<Notification> findByAudienceAndReadAtIsNullOrderByCreatedAtDescIdDesc(
            NotificationAudience audience, Pageable pageable);

    long countByAudienceAndReadAtIsNull(NotificationAudience audience);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE Notification n SET n.readAt = :now " +
           "WHERE n.user.id = :userId AND n.audience = com.utecommerce.entity.NotificationAudience.USER AND n.readAt IS NULL")
    int markAllUserNotificationsAsRead(@Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE Notification n SET n.readAt = :now " +
           "WHERE n.audience = com.utecommerce.entity.NotificationAudience.ADMIN AND n.readAt IS NULL")
    int markAllAdminNotificationsAsRead(@Param("now") LocalDateTime now);
}
