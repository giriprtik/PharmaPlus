/*
  00_create_database.sql  -  run ONCE per environment, as sa / a DBA.
  This is infrastructure, not a Flyway migration: creating databases and
  logins needs server-level rights the app must never have.

  Run (sqlcmd variables supply the passwords, so none are stored in git):
    sqlcmd -S localhost -U sa -P "<sa password>" -C -i 00_create_database.sql \
      -v MIGRATOR_PASSWORD="ChangeMe_Migrator#2026" APP_PASSWORD="ChangeMe_App#2026"
*/

IF DB_ID('PharmaPlus') IS NULL
    CREATE DATABASE PharmaPlus COLLATE Latin1_General_100_CI_AS_SC;  -- _SC: full Unicode (Nepali) in NVARCHAR
GO

-- Read Committed Snapshot: readers don't block writers and writers don't block readers.
-- Without it, a long stock report can stall the POS counter. Most important SQL Server
-- setting for this app. (Cannot run inside a transaction, hence here and not in Flyway.)
ALTER DATABASE PharmaPlus SET READ_COMMITTED_SNAPSHOT ON WITH ROLLBACK IMMEDIATE;
ALTER DATABASE PharmaPlus SET ALLOW_SNAPSHOT_ISOLATION ON;
GO

-- Two logins, two jobs (Rev 2, section 6.2)
IF SUSER_ID('pp_migrator') IS NULL
    CREATE LOGIN pp_migrator WITH PASSWORD = '$(MIGRATOR_PASSWORD)', DEFAULT_DATABASE = PharmaPlus, CHECK_POLICY = ON;
IF SUSER_ID('pp_app') IS NULL
    CREATE LOGIN pp_app      WITH PASSWORD = '$(APP_PASSWORD)',      DEFAULT_DATABASE = PharmaPlus, CHECK_POLICY = ON;
GO

USE PharmaPlus;
GO

-- Migrator: owns the schema (CREATE/ALTER TABLE). Used only by Flyway at startup.
IF DATABASE_PRINCIPAL_ID('pp_migrator') IS NULL CREATE USER pp_migrator FOR LOGIN pp_migrator;
ALTER ROLE db_owner ADD MEMBER pp_migrator;

-- Runtime role: read/write data, run procedures, NO DDL.
-- Migrations DENY extra rights on append-only tables to this role
-- (audit_log now, stock_ledger and narcotic_register later).
IF DATABASE_PRINCIPAL_ID('pp_runtime') IS NULL CREATE ROLE pp_runtime;
ALTER ROLE db_datareader ADD MEMBER pp_runtime;
ALTER ROLE db_datawriter ADD MEMBER pp_runtime;
GRANT EXECUTE TO pp_runtime;

IF DATABASE_PRINCIPAL_ID('pp_app') IS NULL CREATE USER pp_app FOR LOGIN pp_app;
ALTER ROLE pp_runtime ADD MEMBER pp_app;
GO

PRINT 'PharmaPlus database, logins and roles are ready.';
