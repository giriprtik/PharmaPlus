-- V014: who may set up document number series. Checked against the company in the URL (company-scoped).
INSERT INTO dbo.permission (code, description, created_at, created_by, updated_at, updated_by)
VALUES ('platform.numbering.manage', N'Set up document number series (invoices, returns, GRN, ...)',
        SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway');

INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM dbo.role r
JOIN dbo.permission p ON p.code = 'platform.numbering.manage'
WHERE r.code IN ('SYSTEM_ADMIN', 'OWNER');