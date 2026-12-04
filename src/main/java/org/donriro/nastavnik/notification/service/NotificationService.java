package org.donriro.nastavnik.notification.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.notification.dto.response.NotificationResponse;
import org.donriro.nastavnik.notification.dto.response.NotificationUnreadCountResponse;
import org.donriro.nastavnik.notification.entity.Notification;
import org.donriro.nastavnik.notification.repository.NotificationRepository;
import org.donriro.nastavnik.notification.status.NotificationType;
import org.donriro.nastavnik.security.principal.CustomUserDetails;
import org.donriro.nastavnik.user.entity.User;
import org.donriro.nastavnik.user.status.AccountStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationService {

    private final NotificationRepository notificationRepository;

    /**
     * Возвращает уведомления текущего пользователя.
     */
    public Page<NotificationResponse> getNotifications(Pageable pageable) {
        User currentUser = getCurrentUser();

        return notificationRepository
                .findAllByRecipient_IdOrderByCreatedAtDesc(currentUser.getId(), pageable)
                .map(NotificationResponse::from);
    }

    /**
     * Возвращает количество непрочитанных уведомлений.
     */
    public NotificationUnreadCountResponse getUnreadCount() {
        User currentUser = getCurrentUser();

        long count = notificationRepository.countByRecipient_IdAndReadAtIsNull(currentUser.getId());

        return new NotificationUnreadCountResponse(count);
    }

    /**
     * Отмечает конкретное уведомление прочитанным.
     */
    @Transactional
    public void markAsRead(Long notificationId) {
        User currentUser = getCurrentUser();

        Notification notification = notificationRepository
                .findByIdAndRecipient_Id(notificationId, currentUser.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Уведомление не найдено."));

        if (!notification.isRead()) {
            notification.setReadAt(Instant.now());
        }
    }

    /**
     * Отмечает все уведомления текущего пользователя прочитанными.
     */
    @Transactional
    public void markAllAsRead() {
        User currentUser = getCurrentUser();

        notificationRepository.markAllAsRead(currentUser.getId(), Instant.now());
    }

    /**
     * Создаёт уведомление для указанного пользователя.
     * Вызывается из бизнес-операций внутри их транзакций.
     */
    @Transactional
    public void create(User recipient, User actor, NotificationType type, String title, String message, String relatedEntityType, Long relatedEntityId) {
        Objects.requireNonNull(recipient, "Получатель уведомления не может быть null.");
        Objects.requireNonNull(type, "Тип уведомления не может быть null.");

        String normalizedTitle = normalizeRequiredText(title, 200, "Заголовок");
        String normalizedMessage = normalizeRequiredText(message, 1000, "Текст уведомления");

        String normalizedEntityType = relatedEntityType == null || relatedEntityType.isBlank() ? null : relatedEntityType.trim();

        if (normalizedEntityType != null && normalizedEntityType.length() > 30) {
            throw new IllegalArgumentException("Тип связанной сущности не может превышать 30 символов.");
        }

        Notification notification = new Notification();
        notification.setRecipient(recipient);
        notification.setActor(actor);
        notification.setType(type);
        notification.setTitle(normalizedTitle);
        notification.setMessage(normalizedMessage);
        notification.setRelatedEntityType(normalizedEntityType);
        notification.setRelatedEntityId(relatedEntityId);

        notificationRepository.save(notification);
    }

    /**
     * Проверяет и нормализует обязательный текст уведомления.
     */
    private String normalizeRequiredText(String value, int maxLength, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " уведомления не может быть пустым.");
        }

        String normalized = value.trim();

        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(
                    fieldName + " уведомления не может превышать " + maxLength + " символов."
            );
        }

        return normalized;
    }

    /**
     * Получает текущего авторизованного пользователя.
     */
    private User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null || !(authentication.getPrincipal() instanceof CustomUserDetails userDetails)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Необходимо авторизоваться.");
        }

        User user = userDetails.getUser();

        if (user.isBlocked() || user.getAccountStatus() != AccountStatus.ACCEPTED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Учётная запись должна быть подтверждена и не заблокирована.");
        }

        return user;
    }
}

