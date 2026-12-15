package org.donriro.nastavnik.notification.service;

import lombok.RequiredArgsConstructor;
import org.donriro.nastavnik.notification.dto.response.NotificationResponse;
import org.donriro.nastavnik.notification.dto.response.NotificationTargetResponse;
import org.donriro.nastavnik.notification.dto.response.NotificationUnreadCountResponse;
import org.donriro.nastavnik.notification.entity.Notification;
import org.donriro.nastavnik.notification.repository.NotificationRepository;
import org.donriro.nastavnik.notification.status.NotificationType;
import org.donriro.nastavnik.program.entity.MentorshipProgram;
import org.donriro.nastavnik.program.repository.*;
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
    private final MentorshipProgramRepository mentorshipProgramRepository;
    private final ProgramTaskRepository programTaskRepository;
    private final ProfessionalDeficitRepository professionalDeficitRepository;
    private final ProgramTaskMaterialRepository programTaskMaterialRepository;
    private final ProgramEventRepository programEventRepository;
    private final ProgramTaskEventRepository programTaskEventRepository;

    /**
     * Возвращает уведомления текущего пользователя.
     *
     * При unreadOnly=true возвращаются только непрочитанные уведомления.
     */
    public Page<NotificationResponse> getNotifications(Pageable pageable, boolean unreadOnly) {
        User currentUser = getCurrentUser();

        Page<Notification> notifications = unreadOnly
                ? notificationRepository
                .findAllByRecipient_IdAndReadAtIsNullOrderByCreatedAtDesc(currentUser.getId(), pageable)
                : notificationRepository
                .findAllByRecipient_IdOrderByCreatedAtDesc(currentUser.getId(), pageable);

        return notifications.map(NotificationResponse::from);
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
     * Определяет целевую ППН для перехода из уведомления.
     *
     * Доступ к уведомлению проверяется по получателю.
     * Дополнительно проверяется участие пользователя в соответствующей паре.
     */
    public NotificationTargetResponse getNotificationTarget(Long notificationId) {
        User currentUser = getCurrentUser();

        Notification notification = notificationRepository
                .findByIdAndRecipient_Id(notificationId, currentUser.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Уведомление не найдено."));

        String entityType = notification.getRelatedEntityType();
        Long entityId = notification.getRelatedEntityId();

        if (entityType == null || entityId == null) {
            return emptyTarget(notification);
        }

        return switch (entityType) {
            case "PROGRAM" -> mentorshipProgramRepository.findById(entityId)
                    .map(program -> createProgramTarget(
                            notification,
                            program,
                            null,
                            "PROGRAM",
                            currentUser.getId()
                    ))
                    .orElseGet(() -> emptyTarget(notification));

            case "TASK" -> programTaskRepository.findById(entityId)
                    .map(task -> createProgramTarget(
                            notification,
                            task.getProgram(),
                            task.getId(),
                            "TASK",
                            currentUser.getId()
                    ))
                    .orElseGet(() -> emptyTarget(notification));

            case "DEFICIT" -> professionalDeficitRepository.findById(entityId)
                    .map(deficit -> createProgramTarget(
                            notification,
                            deficit.getProgram(),
                            null,
                            "DEFICIT",
                            currentUser.getId()
                    ))
                    .orElseGet(() -> emptyTarget(notification));

            case "TASK_MATERIAL" -> programTaskMaterialRepository.findById(entityId)
                    .map(material -> createProgramTarget(
                            notification,
                            material.getTask().getProgram(),
                            material.getTask().getId(),
                            "TASK_MATERIAL",
                            currentUser.getId()
                    ))
                    .orElseGet(() -> emptyTarget(notification));

            case "PROGRAM_EVENT" -> programEventRepository.findById(entityId)
                    .map(programEvent -> createProgramTarget(
                            notification,
                            programEvent.getProgram(),
                            null,
                            "PROGRAM_EVENT",
                            currentUser.getId()
                    ))
                    .orElseGet(() -> emptyTarget(notification));

            case "TASK_EVENT" -> programTaskEventRepository.findById(entityId)
                    .map(taskEvent -> createProgramTarget(
                            notification,
                            taskEvent.getTask().getProgram(),
                            taskEvent.getTask().getId(),
                            "TASK_EVENT",
                            currentUser.getId()
                    ))
                    .orElseGet(() -> emptyTarget(notification));

            default -> emptyTarget(notification);
        };
    }

    /**
     * Формирует данные перехода к ППН.
     *
     * Проверяет, что текущий пользователь является наставником
     * или наставляемым в соответствующей паре.
     */
    private NotificationTargetResponse createProgramTarget(
            Notification notification,
            MentorshipProgram program,
            Long taskId,
            String targetType,
            Long currentUserId
    ) {
        if (program == null || program.getMentorship() == null) {
            return emptyTarget(notification);
        }

        Long mentorId = program.getMentorship().getMentor().getId();
        Long menteeId = program.getMentorship().getMentee().getId();

        if (!Objects.equals(currentUserId, mentorId) && !Objects.equals(currentUserId, menteeId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "У вас нет доступа к этой программе наставничества.");
        }

        return new NotificationTargetResponse(
                notification.getId(),
                notification.getRelatedEntityType(),
                notification.getRelatedEntityId(),
                targetType,
                program.getId(),
                program.getMentorship().getId(),
                taskId
        );
    }

    /**
     * Формирует ответ, если для уведомления нет доступной цели перехода.
     */
    private NotificationTargetResponse emptyTarget(Notification notification) {
        return new NotificationTargetResponse(
                notification.getId(),
                notification.getRelatedEntityType(),
                notification.getRelatedEntityId(),
                "NONE",
                null,
                null,
                null
        );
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

