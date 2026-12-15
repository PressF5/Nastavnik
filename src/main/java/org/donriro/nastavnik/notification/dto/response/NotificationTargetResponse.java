package org.donriro.nastavnik.notification.dto.response;

public record NotificationTargetResponse(
        Long notificationId,
        String relatedEntityType,
        Long relatedEntityId,
        String targetType,
        Long programId,
        Long mentorshipId,
        Long taskId
) {
}