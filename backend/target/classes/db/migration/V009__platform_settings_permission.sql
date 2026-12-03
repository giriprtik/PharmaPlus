-- V009: who may view and change system settings. SYSTEM_ADMIN only (settings are global).
INSERT INTO dbo.permission (code, description, created_at, created_by, updated_at, updated_by)
VALUES ('platform.settings.manage', N'View and change system settings (timeouts, lockout, password length, POS limits)',
        SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway');

INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM dbo.role r
JOIN dbo.permission p ON p.code = 'platform.settings.manage'
WHERE r.code IN ('SYSTEM_ADMIN', 'OWNER');