--liquibase formatted sql
--changeset nastavnik:033-add-academic-year-actual-end-date

ALTER TABLE academic_year
    ADD COLUMN actual_end_date DATE;

ALTER TABLE academic_year
    ADD CONSTRAINT chk_academic_year_actual_end_date
    CHECK (
        actual_end_date IS NULL
        OR (
            actual_end_date >= start_date
            AND actual_end_date <= end_date
        )
    );