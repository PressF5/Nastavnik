--liquibase formatted sql
--changeset nastavnik:055-cascade-delete-mentorship-data

-- Удаление наставника или наставляемого удаляет все связанные пары
-- независимо от их статуса. Наставляемые, связанные с удаляемым наставником,
-- остаются самостоятельными учётными записями и освобождаются для новых пар.

ALTER TABLE mentorship
    DROP CONSTRAINT fk_mentorship_mentor_msu;
ALTER TABLE mentorship
    ADD CONSTRAINT fk_mentorship_mentor_msu
        FOREIGN KEY (mentor_id, msu_id)
        REFERENCES users (id, msu_id)
        ON DELETE CASCADE;

ALTER TABLE mentorship
    DROP CONSTRAINT fk_mentorship_mentee_msu;
ALTER TABLE mentorship
    ADD CONSTRAINT fk_mentorship_mentee_msu
        FOREIGN KEY (mentee_id, msu_id)
        REFERENCES users (id, msu_id)
        ON DELETE CASCADE;

-- Аудит конкретной пары удаляется вместе с самой парой.
ALTER TABLE mentorship_audit_log
    DROP CONSTRAINT fk_mentorship_audit_log_mentorship_msu;
ALTER TABLE mentorship_audit_log
    ADD CONSTRAINT fk_mentorship_audit_log_mentorship_msu
        FOREIGN KEY (mentorship_id, msu_id)
        REFERENCES mentorship (id, msu_id)
        ON DELETE CASCADE;

-- ИПН и все вложенные данные должны удаляться вместе с парой.
ALTER TABLE mentorship_program
    DROP CONSTRAINT fk_program_mentorship;
ALTER TABLE mentorship_program
    ADD CONSTRAINT fk_program_mentorship
        FOREIGN KEY (mentorship_id)
        REFERENCES mentorship (id)
        ON DELETE CASCADE;

ALTER TABLE program_stage
    DROP CONSTRAINT fk_program_stage_program;
ALTER TABLE program_stage
    ADD CONSTRAINT fk_program_stage_program
        FOREIGN KEY (program_id)
        REFERENCES mentorship_program (id)
        ON DELETE CASCADE;

ALTER TABLE program_approval
    DROP CONSTRAINT fk_program_approval_program;
ALTER TABLE program_approval
    ADD CONSTRAINT fk_program_approval_program
        FOREIGN KEY (program_id)
        REFERENCES mentorship_program (id)
        ON DELETE CASCADE;

ALTER TABLE program_change_history
    DROP CONSTRAINT fk_program_change_history_program;
ALTER TABLE program_change_history
    ADD CONSTRAINT fk_program_change_history_program
        FOREIGN KEY (program_id)
        REFERENCES mentorship_program (id)
        ON DELETE CASCADE;

ALTER TABLE program_task
    DROP CONSTRAINT fk_program_task_program;
ALTER TABLE program_task
    ADD CONSTRAINT fk_program_task_program
        FOREIGN KEY (program_id)
        REFERENCES mentorship_program (id)
        ON DELETE CASCADE;

ALTER TABLE program_task
    DROP CONSTRAINT fk_program_task_stage;
ALTER TABLE program_task
    ADD CONSTRAINT fk_program_task_stage
        FOREIGN KEY (stage_id, program_id)
        REFERENCES program_stage (id, program_id)
        ON DELETE CASCADE;

ALTER TABLE professional_deficit
    DROP CONSTRAINT fk_professional_deficit_program;
ALTER TABLE professional_deficit
    ADD CONSTRAINT fk_professional_deficit_program
        FOREIGN KEY (program_id)
        REFERENCES mentorship_program (id)
        ON DELETE CASCADE;

ALTER TABLE professional_deficit_review
    DROP CONSTRAINT fk_professional_deficit_review_deficit;
ALTER TABLE professional_deficit_review
    ADD CONSTRAINT fk_professional_deficit_review_deficit
        FOREIGN KEY (deficit_id)
        REFERENCES professional_deficit (id)
        ON DELETE CASCADE;

ALTER TABLE program_task_material
    DROP CONSTRAINT fk_program_task_material_task;
ALTER TABLE program_task_material
    ADD CONSTRAINT fk_program_task_material_task
        FOREIGN KEY (task_id)
        REFERENCES program_task (id)
        ON DELETE CASCADE;

ALTER TABLE program_task_comment
    DROP CONSTRAINT fk_program_task_comment_task;
ALTER TABLE program_task_comment
    ADD CONSTRAINT fk_program_task_comment_task
        FOREIGN KEY (task_id)
        REFERENCES program_task (id)
        ON DELETE CASCADE;

-- Уведомления удаляем вместе с получателем; если удалён только автор,
-- сохраняем уведомление у получателя, очищая ссылку на автора.
ALTER TABLE notification
    DROP CONSTRAINT fk_notification_recipient;
ALTER TABLE notification
    ADD CONSTRAINT fk_notification_recipient
        FOREIGN KEY (recipient_id)
        REFERENCES users (id)
        ON DELETE CASCADE;

ALTER TABLE notification
    DROP CONSTRAINT fk_notification_actor;
ALTER TABLE notification
    ADD CONSTRAINT fk_notification_actor
        FOREIGN KEY (actor_id)
        REFERENCES users (id)
        ON DELETE SET NULL;
