-- V012: align Step 7 tables with standards §1 (found in the docs review).
-- app_setting: keys and numeric values are ASCII → VARCHAR; key check with the standard binary collation.
ALTER TABLE dbo.app_setting DROP CONSTRAINT ck_app_setting_key;
ALTER TABLE dbo.app_setting DROP CONSTRAINT ck_app_setting_value;
ALTER TABLE dbo.app_setting DROP CONSTRAINT uq_app_setting_key;
ALTER TABLE dbo.app_setting ALTER COLUMN setting_key VARCHAR(100) NOT NULL;
ALTER TABLE dbo.app_setting ALTER COLUMN setting_value VARCHAR(200) NOT NULL;
ALTER TABLE dbo.app_setting ADD CONSTRAINT uq_app_setting_key UNIQUE (setting_key);
ALTER TABLE dbo.app_setting ADD CONSTRAINT ck_app_setting_key
    CHECK (REPLACE(setting_key, '-', '') COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^a-z0-9.]%');
ALTER TABLE dbo.app_setting ADD CONSTRAINT ck_app_setting_value CHECK (LEN(setting_value) > 0);

-- bs_calendar_year.status: enums are VARCHAR(30) + CHECK, mapped with @Enumerated(STRING).
ALTER TABLE dbo.bs_calendar_year DROP CONSTRAINT ck_bs_calendar_year_status;
ALTER TABLE dbo.bs_calendar_year ALTER COLUMN status VARCHAR(30) NOT NULL;
ALTER TABLE dbo.bs_calendar_year ADD CONSTRAINT ck_bs_calendar_year_status
    CHECK (status IN ('OFFICIAL', 'PUBLISHED_SOURCES', 'PROJECTED'));