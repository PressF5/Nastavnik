--liquibase formatted sql
--changeset nastavnik:037-create-notification

CREATE TABLE notification (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recipient_id        BIGINT NOT NULL,
    actor_id            BIGINT,
    type                VARCHAR(50) NOT NULL,
    title               VARCHAR(200) NOT NULL,
    message             VARCHAR(1000) NOT NULL,
    related_entity_type VARCHAR(30),
    related_entity_id   BIGINT,
    read_at             TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_notification_recipient
        FOREIGN KEY (recipient_id)
        REFERENCES users (id)
        ON DELETE RESTRICT,

    CONSTRAINT fk_notification_actor
        FOREIGN KEY (actor_id)
        REFERENCES users (id)
        ON DELETE RESTRICT
);

-- Список уведомлений пользователя: от новых к старым.
CREATE INDEX idx_notification_recipient_created
    ON notification (recipient_id, created_at DESC);

-- Быстрое получение количества непрочитанных уведомлений.
CREATE INDEX idx_notification_unread
    ON notification (recipient_id)
    WHERE read_at IS NULL;

-- Поиск уведомлений по связанной сущности.
CREATE INDEX idx_notification_related_entity
    ON notification (related_entity_type, related_entity_id)
    WHERE related_entity_id IS NOT NULL;