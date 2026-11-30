-- V001: the first table is the audit log, because Rev 2 asks for an audit trail
-- from day one and every later module writes to it.
--
-- Flyway naming: V<version>__<description>.sql. It runs each file exactly once,
-- in order, and records it in dbo.flyway_schema_history.
-- RULE: never edit a migration once it has run anywhere. Add V002, V003 ... instead.
-- (Flyway checksums every file and refuses to start if an applied one changed.)

CREATE TABLE dbo.audit_log (
    id              BIGINT IDENTITY(1,1) NOT NULL,
    occurred_at     DATETIME2(3)   NOT NULL CONSTRAINT df_audit_log_occurred_at DEFAULT SYSUTCDATETIME(),
    actor_id        BIGINT         NULL,      -- app_user.id (FK added when identity tables arrive)
    actor_name      NVARCHAR(100)  NULL,      -- denormalised: readable even if the user is renamed
    action          NVARCHAR(60)   NOT NULL,  -- e.g. LOGIN_FAILED, SALE_POSTED, STOCK_ADJUSTED
    entity_type     NVARCHAR(60)   NULL,      -- e.g. SalesInvoice
    entity_id       NVARCHAR(64)   NULL,
    reason          NVARCHAR(500)  NULL,
    correlation_id  NVARCHAR(64)   NULL,      -- ties together every row written by one request
    before_json     NVARCHAR(MAX)  NULL,
    after_json      NVARCHAR(MAX)  NULL,
    client_ip       NVARCHAR(45)   NULL,      -- 45 chars fits IPv6
    CONSTRAINT pk_audit_log PRIMARY KEY CLUSTERED (id)
);

CREATE INDEX ix_audit_log_entity ON dbo.audit_log (entity_type, entity_id, occurred_at);
CREATE INDEX ix_audit_log_actor  ON dbo.audit_log (actor_id, occurred_at);

-- Append-only, enforced by the DATABASE, not just by code:
-- the runtime role can INSERT and SELECT, but never change or remove history.
-- (pp_runtime is created by ops/sql/00_create_database.sql.)
DENY UPDATE, DELETE ON dbo.audit_log TO pp_runtime;
