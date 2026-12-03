package org.donriro.nastavnik.notification.dto.response;

import org.donriro.nastavnik.notification.entity.Notification;

import java.time.Instant;

public record NotificationResponse(
        Long id,
        String type,
        String title,
        String message,
        String relatedEntityType,
        Long relatedEntityId,
        boolean read,
        Instant createdAt,
        String actorName
) {

    public static NotificationResponse from(Notification notification) {
        String actorName = notification.getActor() == null
                ? null
                : String.join(
                " ",
                notification.getActor().getLastName(),
                notification.getActor().getFirstName(),
                notification.getActor().getMiddleName() == null
                        ? ""
                        : notification.getActor().getMiddleName()
        ).trim().replaceAll("\\s+", " ");

        return new NotificationResponse(
                notification.getId(),
                notification.getType().name(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getRelatedEntityType(),
                notification.getRelatedEntityId(),
                notification.isRead(),
                notification.getCreatedAt(),
                actorName
        );
    }
}
