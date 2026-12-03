-- V008: admin-changed settings only. Defaults live in code (SettingKey); deleting a row = back to default.
CREATE TABLE dbo.app_setting (
    id            BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_app_setting PRIMARY KEY,
    setting_key   NVARCHAR(100) NOT NULL CONSTRAINT uq_app_setting_key UNIQUE,
    setting_value NVARCHAR(200) NOT NULL,
    version       INT           NOT NULL CONSTRAINT df_app_setting_version DEFAULT 0,
    created_at    DATETIME2(3)  NOT NULL,
    created_by    NVARCHAR(100) NOT NULL,
    updated_at    DATETIME2(3)  NOT NULL,
    updated_by    NVARCHAR(100) NOT NULL,
    CONSTRAINT ck_app_setting_key   CHECK (REPLACE(setting_key, N'-', N'') COLLATE Latin1_General_BIN NOT LIKE N'%[^a-z0-9.]%'),
    CONSTRAINT ck_app_setting_value CHECK (LEN(setting_value) > 0)
);