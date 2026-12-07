--liquibase formatted sql
--changeset nastavnik:046-add-program-final-conclusion

ALTER TABLE mentorship_program
    ADD COLUMN final_conclusion TEXT;