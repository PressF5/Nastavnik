package org.donriro.nastavnik.notification.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.donriro.nastavnik.config.common.persistence.AuditLogBaseEntity;
import org.donriro.nastavnik.notification.status.NotificationType;
import org.donriro.nastavnik.user.entity.User;

import java.time.Instant;

@Entity
@Table(name = "notification")
@Getter
@Setter
@NoArgsConstructor
public class Notification extends AuditLogBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Пользователь, которому предназначено уведомление.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_id", nullable = false)
    private User recipient;

    /**
     * Пользователь, вызвавший событие.
     * Может отсутствовать, если уведомление создано системой.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id")
    private User actor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private NotificationType type;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, length = 1000)
    private String message;

    /**
     * Тип связанной сущности: PROGRAM, TASK, EVENT и т. д.
     */
    @Column(name = "related_entity_type", length = 30)
    private String relatedEntityType;

    /**
     * Идентификатор связанной сущности.
     */
    @Column(name = "related_entity_id")
    private Long relatedEntityId;

    /**
     * Время прочтения. null означает непрочитанное уведомление.
     */
    @Column(name = "read_at")
    private Instant readAt;

    public boolean isRead() {
        return readAt != null;
    }
}