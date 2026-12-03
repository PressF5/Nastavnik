--liquibase formatted sql
--changeset nastavnik:036-create-program-change-history

CREATE TABLE program_change_history (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    program_id      BIGINT NOT NULL,
    entity_type     VARCHAR(30) NOT NULL,
    entity_id       BIGINT NOT NULL,
    action          VARCHAR(20) NOT NULL,
    old_values      JSONB,
    new_values      JSONB,
    changed_by      BIGINT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_program_change_history_program
        FOREIGN KEY (program_id)
        REFERENCES mentorship_program (id)
        ON DELETE RESTRICT,

    CONSTRAINT fk_program_change_history_user
        FOREIGN KEY (changed_by)
        REFERENCES users (id)
        ON DELETE RESTRICT,

    CONSTRAINT chk_program_change_history_entity_type
        CHECK (entity_type IN ('PROGRAM', 'STAGE', 'TASK', 'DEFICIT', 'EVENT')),

    CONSTRAINT chk_program_change_history_action
        CHECK (action IN ('CREATED', 'UPDATED', 'DELETED'))
);

CREATE INDEX idx_program_change_history_program_created
    ON program_change_history (program_id, created_at DESC);

CREATE INDEX idx_program_change_history_entity
    ON program_change_history (entity_type, entity_id);