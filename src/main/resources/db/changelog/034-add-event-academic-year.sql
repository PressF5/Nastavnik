--liquibase formatted sql
--changeset nastavnik:034-add-event-academic-year

ALTER TABLE event
    ADD COLUMN academic_year_id BIGINT;

-- Привязываем мероприятие к учебному году,
-- в границах которого полностью находится его период.
UPDATE event e
SET academic_year_id = ay.id
FROM academic_year ay
WHERE e.start_at::DATE >= ay.start_date
  AND e.end_at::DATE <= COALESCE(ay.actual_end_date, ay.end_date);

-- Не допускаем незаметной потери привязки старых мероприятий.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM event
        WHERE academic_year_id IS NULL
    ) THEN
        RAISE EXCEPTION
            'Не все мероприятия удалось привязать к учебным годам. Проверьте даты мероприятий.';
    END IF;
END $$;

ALTER TABLE event
    ALTER COLUMN academic_year_id SET NOT NULL;

ALTER TABLE event
    ADD CONSTRAINT fk_event_academic_year
        FOREIGN KEY (academic_year_id)
        REFERENCES academic_year (id);

CREATE INDEX idx_event_academic_year
    ON event (academic_year_id);