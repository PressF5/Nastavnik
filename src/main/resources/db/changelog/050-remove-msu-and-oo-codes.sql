--liquibase formatted sql
--changeset nastavnik:050-remove-msu-and-oo-codes

ALTER TABLE msu
    DROP CONSTRAINT uk_msu_region_code;

ALTER TABLE msu
    DROP COLUMN code;

ALTER TABLE educational_organization
    DROP CONSTRAINT uk_oo_msu_code;

ALTER TABLE educational_organization
    DROP COLUMN code;