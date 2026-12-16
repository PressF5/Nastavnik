-- Сброс пароля регионального администратора.
-- Временный пароль: Password123!
-- После входа пользователь обязан установить собственный пароль.
--
-- Выполнять вручную от имени пользователя PostgreSQL,
-- имеющего права на создание расширения и изменение таблиц.

CREATE EXTENSION IF NOT EXISTS pgcrypto;

BEGIN;

DO
$$
DECLARE
    v_role_id SMALLINT;
    v_user_count INTEGER;
    v_updated_count INTEGER;
BEGIN
    SELECT id
    INTO v_role_id
    FROM role
    WHERE code = 'REGION_ADMIN';

    IF v_role_id IS NULL THEN
        RAISE EXCEPTION
            'Роль REGION_ADMIN не найдена';
    END IF;

    SELECT COUNT(*)
    INTO v_user_count
    FROM users
    WHERE role_id = v_role_id;

    IF v_user_count <> 1 THEN
        RAISE EXCEPTION
            'Ожидалась одна учётная запись REGION_ADMIN, найдено: %',
            v_user_count;
    END IF;

    UPDATE users
    SET
        password_hash = crypt('Password123!', gen_salt('bf', 12)),
        must_change_password = TRUE,
        updated_at = CURRENT_TIMESTAMP
    WHERE role_id = v_role_id;

    GET DIAGNOSTICS v_updated_count = ROW_COUNT;

    IF v_updated_count <> 1 THEN
        RAISE EXCEPTION
            'Не удалось сбросить пароль регионального администратора';
    END IF;

    UPDATE refresh_token
    SET revoked_at = CURRENT_TIMESTAMP
    WHERE user_id IN (
        SELECT id
        FROM users
        WHERE role_id = v_role_id
    )
      AND revoked_at IS NULL;

    RAISE NOTICE
        'Пароль регионального администратора сброшен. Требуется смена при входе.';
END
$$;

COMMIT;