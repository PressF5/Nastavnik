--liquibase formatted sql
--changeset nastavnik:049-add-must-change-password

ALTER TABLE users
    ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN users.must_change_password IS
    'Требуется ли пользователю сменить временный пароль при следующем входе';