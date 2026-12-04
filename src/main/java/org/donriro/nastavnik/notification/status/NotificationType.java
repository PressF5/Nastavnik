package org.donriro.nastavnik.notification.status;

/**
 * Типы уведомлений системы.
 */
public enum NotificationType {

    // ППН
    PROGRAM_CREATED,
    PROGRAM_UPDATED,
    PROGRAM_APPROVED,
    PROGRAM_APPROVAL_REQUIRED,
    PROGRAM_REVISION_REQUIRED,
    PROGRAM_COMPLETED,

    // Задачи ППН
    TASK_ASSIGNED,
    TASK_SUBMITTED,
    TASK_REVISION_REQUIRED,
    TASK_COMPLETED,
    TASK_MATERIAL_ADDED,
    TASK_MATERIAL_UPDATED,
    TASK_MATERIAL_DELETED,

    // Профессиональные дефициты
    DEFICIT_CREATED,
    DEFICIT_UPDATED,
    DEFICIT_REVIEW_REQUIRED,
    DEFICIT_REVISION_REQUIRED,
    DEFICIT_APPROVED,
    DEFICIT_REJECTED,

    // Мероприятия
    EVENT_CREATED,
    EVENT_UPDATED,

    // Наставничество
    MENTORSHIP_CREATED,
    MENTORSHIP_UPDATED
}