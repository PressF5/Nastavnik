--liquibase formatted sql
--changeset nastavnik:039-add-program-task-review-comment

ALTER TABLE program_task
    ADD COLUMN review_comment TEXT;
