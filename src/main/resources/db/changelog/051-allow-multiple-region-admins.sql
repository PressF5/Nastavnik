--liquibase formatted sql
--changeset nastavnik:051-allow-multiple-region-admins

-- Региональные администраторы могут существовать в количестве до трёх
-- на один регион. Ограничение на одну запись по role_id было глобальным
-- и конфликтовало с проверкой лимита в RegistrationService.
DROP INDEX IF EXISTS uk_users_one_region_admin;

-- Индекс ускоряет подсчёт PENDING/ACCEPTED региональных администраторов
-- внутри заблокированной строки региона.
CREATE INDEX IF NOT EXISTS idx_users_region_admin_region_status
    ON users (region_id, account_status)
    WHERE role_id = 1;
