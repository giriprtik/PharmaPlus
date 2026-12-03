-- POS groundwork (ADR-016): the sales.override permission and the CASHIER role.
-- Migrations are immutable: V004 is never edited; changes to seed data always come as new migrations.

INSERT INTO dbo.permission (code, description, created_at, created_by, updated_at, updated_by)
VALUES ('sales.override', N'Approve a cashier''s sensitive action (void, discount above limit, return, reprint, ...)',
        SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway');

INSERT INTO dbo.role (code, name, is_system, created_at, created_by, updated_at, updated_by)
VALUES ('CASHIER', N'Cashier (point of sale)', 1, SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway');

-- Who may approve overrides at the counter.
INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM dbo.role r
JOIN dbo.permission p ON p.code = 'sales.override'
WHERE r.code IN ('SYSTEM_ADMIN', 'OWNER', 'BRANCH_MANAGER');

-- Cashier: reads its own location's master data. Sales permissions arrive with the POS (Step 11).
INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM dbo.role r
JOIN dbo.permission p ON p.code = 'organization.read'
WHERE r.code = 'CASHIER';