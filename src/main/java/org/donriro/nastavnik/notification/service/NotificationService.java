package org.donriro.nastavnik.notification.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.notification.dto.response.NotificationResponse;
import org.donriro.nastavnik.notification.dto.response.NotificationUnreadCountResponse;
import org.donriro.nastavnik.notification.entity.Notification;
import org.donriro.nastavnik.notification.repository.NotificationRepository;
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

