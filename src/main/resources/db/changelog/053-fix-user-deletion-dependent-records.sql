--liquibase formatted sql
--changeset nastavnik:053-fix-user-deletion-dependent-records

-- Удаление учётной записи удаляет её собственные записи аудита и участие наставника
-- в учебных годах. История действий над другими пользователями сохраняется,
-- но actor_id становится NULL, если удалён автор действия.

ALTER TABLE mentor_participation
    DROP CONSTRAINT fk_mentor_participation_mentor;

ALTER TABLE mentor_participation
    ADD CONSTRAINT fk_mentor_participation_mentor
        FOREIGN KEY (mentor_id) REFERENCES users (id) ON DELETE CASCADE;

ALTER TABLE user_audit_log
    DROP CONSTRAINT fk_user_audit_log_user;

ALTER TABLE user_audit_log
    ADD CONSTRAINT fk_user_audit_log_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE;

ALTER TABLE user_audit_log
    DROP CONSTRAINT fk_user_audit_log_actor;

ALTER TABLE user_audit_log
    ADD CONSTRAINT fk_user_audit_log_actor
        FOREIGN KEY (actor_id) REFERENCES users (id) ON DELETE SET NULL;

-- После удаления автора actor_id может быть NULL и для USER-события.
-- Сам тип источника (USER/SYSTEM) по-прежнему проверяется отдельным ограничением.
ALTER TABLE user_audit_log
    DROP CONSTRAINT chk_user_audit_log_actor_source;
