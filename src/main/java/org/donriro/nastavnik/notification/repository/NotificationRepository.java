package org.donriro.nastavnik.notification.repository;

import org.donriro.nastavnik.notification.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import org.donriro.nastavnik.notification.status.NotificationType;
import java.util.Optional;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /**
     * Возвращает уведомления конкретного пользователя.
     * Сначала новые, затем старые.
     */
    @EntityGraph(attributePaths = "actor")
    Page<Notification> findAllByRecipient_IdOrderByCreatedAtDesc(Long recipientId, Pageable pageable);

    /**
     * Находит уведомление только среди уведомлений указанного пользователя.
     */
    Optional<Notification> findByIdAndRecipient_Id(Long notificationId, Long recipientId);

    /**
     * Возвращает количество непрочитанных уведомлений.
     */
    long countByRecipient_IdAndReadAtIsNull(Long recipientId);

    /**
     * Отмечает все непрочитанные уведомления пользователя прочитанными.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Notification n
            set n.readAt = :readAt
            where n.recipient.id = :recipientId
              and n.readAt is null
            """)
    int markAllAsRead(@Param("recipientId") Long recipientId, @Param("readAt") Instant readAt);

    @EntityGraph(attributePaths = "actor")
    Page<Notification> findAllByRecipient_IdAndReadAtIsNullOrderByCreatedAtDesc(Long recipientId, Pageable pageable);

    List<Notification> findAllByRecipient_IdAndTypeAndReadAtIsNull(Long recipientId, NotificationType type);

    boolean existsByActor_IdAndTypeAndReadAtIsNull(Long actorId, NotificationType type);
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Notification n
            set n.readAt = :readAt
            where n.actor.id = :actorId
              and n.recipient.id = :recipientId
              and n.type = :type
              and n.readAt is null
            """)
    int closePasswordResetRequest(
            @Param("actorId") Long actorId,
            @Param("recipientId") Long recipientId,
            @Param("type") NotificationType type,
            @Param("readAt") Instant readAt
    );

}
