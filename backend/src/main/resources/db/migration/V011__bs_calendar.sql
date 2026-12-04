-- V011: Bikram Sambat calendar data. Month lengths are set yearly by the Nepal Panchanga Nirnayak Samiti; no formula.
-- Each row carries its own AD start date, so a mistake in one year can't silently shift the others
-- (the application refuses to start if a year's start != previous start + previous year's days).
-- status: OFFICIAL = checked against the printed official calendar; PUBLISHED_SOURCES = independent published
-- datasets agree, not yet checked by us; PROJECTED = future year, not officially published / sources disagree.
-- Seeded 2070-2090 on 2026-12-03 from our team's adbs library (dhiraj-var/adbs, nepali_dates.csv), cross-checked
-- against three open-source datasets: 2070-2083 all agree; 2084-2090 are projections (see notes, Q-CAL-1).
CREATE TABLE dbo.bs_calendar_year (
    id            BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_bs_calendar_year PRIMARY KEY,
    bs_year       SMALLINT      NOT NULL CONSTRAINT uq_bs_calendar_year UNIQUE,
    ad_start_date DATE          NOT NULL CONSTRAINT uq_bs_calendar_year_start UNIQUE,
    d01 TINYINT NOT NULL, d02 TINYINT NOT NULL, d03 TINYINT NOT NULL, d04 TINYINT NOT NULL,
    d05 TINYINT NOT NULL, d06 TINYINT NOT NULL, d07 TINYINT NOT NULL, d08 TINYINT NOT NULL,
    d09 TINYINT NOT NULL, d10 TINYINT NOT NULL, d11 TINYINT NOT NULL, d12 TINYINT NOT NULL,
    status        NVARCHAR(20)  NOT NULL,
    version       INT           NOT NULL CONSTRAINT df_bs_calendar_year_version DEFAULT 0,
    created_at    DATETIME2(3)  NOT NULL,
    created_by    NVARCHAR(100) NOT NULL,
    updated_at    DATETIME2(3)  NOT NULL,
    updated_by    NVARCHAR(100) NOT NULL,
    CONSTRAINT ck_bs_calendar_year_range  CHECK (bs_year BETWEEN 2000 AND 2200),
    CONSTRAINT ck_bs_calendar_year_days   CHECK (
        d01 BETWEEN 29 AND 32 AND d02 BETWEEN 29 AND 32 AND d03 BETWEEN 29 AND 32 AND d04 BETWEEN 29 AND 32 AND
        d05 BETWEEN 29 AND 32 AND d06 BETWEEN 29 AND 32 AND d07 BETWEEN 29 AND 32 AND d08 BETWEEN 29 AND 32 AND
        d09 BETWEEN 29 AND 32 AND d10 BETWEEN 29 AND 32 AND d11 BETWEEN 29 AND 32 AND d12 BETWEEN 29 AND 32),
    CONSTRAINT ck_bs_calendar_year_status CHECK (status IN ('OFFICIAL', 'PUBLISHED_SOURCES', 'PROJECTED'))
);

INSERT INTO dbo.bs_calendar_year
    (bs_year, ad_start_date, d01, d02, d03, d04, d05, d06, d07, d08, d09, d10, d11, d12, status,
     created_at, created_by, updated_at, updated_by)
SELECT v.*, SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway'
FROM (VALUES
(2070, '2013-04-14', 31, 31, 31, 32, 31, 31, 29, 30, 30, 29, 30, 30, 'PUBLISHED_SOURCES'),
(2071, '2014-04-14', 31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30, 'PUBLISHED_SOURCES'),
(2072, '2015-04-14', 31, 32, 31, 32, 31, 30, 30, 29, 30, 29, 30, 30, 'PUBLISHED_SOURCES'),
(2073, '2016-04-13', 31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 31, 'PUBLISHED_SOURCES'),
(2074, '2017-04-14', 31, 31, 31, 32, 31, 31, 30, 29, 30, 29, 30, 30, 'PUBLISHED_SOURCES'),
(2075, '2018-04-14', 31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30, 'PUBLISHED_SOURCES'),
(2076, '2019-04-14', 31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 30, 'PUBLISHED_SOURCES'),
(2077, '2020-04-13', 31, 32, 31, 32, 31, 30, 30, 30, 29, 30, 29, 31, 'PUBLISHED_SOURCES'),
(2078, '2021-04-14', 31, 31, 31, 32, 31, 31, 30, 29, 30, 29, 30, 30, 'PUBLISHED_SOURCES'),
(2079, '2022-04-14', 31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30, 'PUBLISHED_SOURCES'),
(2080, '2023-04-14', 31, 32, 31, 32, 31, 30, 30, 30, 29, 29, 30, 30, 'PUBLISHED_SOURCES'),
(2081, '2024-04-13', 31, 32, 31, 32, 31, 30, 30, 30, 29, 30, 29, 31, 'PUBLISHED_SOURCES'),
(2082, '2025-04-14', 31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30, 'PUBLISHED_SOURCES'),
(2083, '2026-04-14', 31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30, 'PUBLISHED_SOURCES'),
(2084, '2027-04-14', 31, 31, 32, 31, 31, 30, 30, 30, 29, 30, 30, 30, 'PROJECTED'),
(2085, '2028-04-13', 31, 32, 31, 32, 30, 31, 30, 30, 29, 30, 30, 30, 'PROJECTED'),
(2086, '2029-04-14', 30, 32, 31, 32, 31, 30, 30, 30, 29, 30, 30, 30, 'PROJECTED'),
(2087, '2030-04-14', 31, 31, 32, 31, 31, 31, 30, 30, 29, 30, 30, 30, 'PROJECTED'),
(2088, '2031-04-15', 30, 31, 32, 32, 30, 31, 30, 30, 29, 30, 30, 30, 'PROJECTED'),
(2089, '2032-04-14', 30, 32, 31, 32, 31, 30, 30, 30, 29, 30, 30, 30, 'PROJECTED'),
(2090, '2033-04-14', 30, 32, 31, 32, 31, 30, 30, 30, 29, 30, 30, 30, 'PROJECTED')
) AS v (bs_year, ad_start_date, d01, d02, d03, d04, d05, d06, d07, d08, d09, d10, d11, d12, status);