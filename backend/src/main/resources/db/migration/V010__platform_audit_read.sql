-- V010: who may read the audit log, and indexes for the viewer's filters.
INSERT INTO dbo.permission (code, description, created_at, created_by, updated_at, updated_by)
VALUES ('platform.audit.read', N'Read the audit log (sign-ins, user changes, overrides, settings)',
        SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway');

INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM dbo.role r
JOIN dbo.permission p ON p.code = 'platform.audit.read'
WHERE r.code IN ('SYSTEM_ADMIN', 'OWNER');

-- Date-range listing (default view) and "show me every X" filters.
CREATE INDEX ix_audit_log_occurred ON dbo.audit_log (occurred_at);
CREATE INDEX ix_audit_log_action   ON dbo.audit_log (action, occurred_at);