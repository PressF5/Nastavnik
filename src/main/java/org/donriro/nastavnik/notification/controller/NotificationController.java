package org.donriro.nastavnik.notification.controller;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.notification.dto.response.NotificationResponse;
import org.donriro.nastavnik.notification.dto.response.NotificationTargetResponse;
import org.donriro.nastavnik.notification.dto.response.NotificationUnreadCountResponse;
import org.donriro.nastavnik.notification.service.NotificationService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class NotificationController {

    private final NotificationService notificationService;

    /**
     * Получает страницу уведомлений текущего пользователя.
     */
    @GetMapping
    public ResponseEntity<Page<NotificationResponse>> getNotifications(@PageableDefault(size = 20) Pageable pageable, @RequestParam(defaultValue = "false") boolean unreadOnly) {
        return ResponseEntity.ok(notificationService.getNotifications(pageable, unreadOnly));
    }

    /**
     * Получает количество непрочитанных уведомлений.
     */
    @GetMapping("/unread-count")
    public ResponseEntity<NotificationUnreadCountResponse> getUnreadCount() {
        return ResponseEntity.ok(notificationService.getUnreadCount());
    }

    /**
     * Отмечает конкретное уведомление прочитанным.
     */
    @PatchMapping("/{id}/read")
    public ResponseEntity<Void> markAsRead(@PathVariable Long id) {
        notificationService.markAsRead(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Отмечает все уведомления прочитанными.
     */
    @PatchMapping("/read-all")
    public ResponseEntity<Void> markAllAsRead() {
        notificationService.markAllAsRead();
        return ResponseEntity.noContent().build();
    }

    /**
     * Возвращает данные для перехода из уведомления к связанной ППН.
     */
    @GetMapping("/{id}/target")
    public ResponseEntity<NotificationTargetResponse> getNotificationTarget(@PathVariable Long id) {
        return ResponseEntity.ok(notificationService.getNotificationTarget(id));
    }
}
