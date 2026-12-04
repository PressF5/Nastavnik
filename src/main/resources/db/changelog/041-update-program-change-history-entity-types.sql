--liquibase formatted sql
--changeset nastavnik:041-update-program-change-history-entity-types

ALTER TABLE program_change_history
    DROP CONSTRAINT chk_program_change_history_entity_type;

ALTER TABLE program_change_history
    ADD CONSTRAINT chk_program_change_history_entity_type
        CHECK (entity_type IN (
            'PROGRAM',
            'STAGE',
            'TASK',
            'TASK_MATERIAL',
            'DEFICIT',
            'EVENT'
        ));