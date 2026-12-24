--liquibase formatted sql
--changeset nastavnik:054-add-personal-data-consent

ALTER TABLE users
    ADD COLUMN personal_data_consent_given BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN personal_data_consent_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN personal_data_consent_version VARCHAR(32);

COMMENT ON COLUMN users.personal_data_consent_given IS 'Подтверждено ли согласие на обработку персональных данных';
COMMENT ON COLUMN users.personal_data_consent_at IS 'Дата и время подтверждения согласия';
COMMENT ON COLUMN users.personal_data_consent_version IS 'Версия документа согласия';
