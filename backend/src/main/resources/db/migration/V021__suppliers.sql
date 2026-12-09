-- ADR-022 P1: shared supplier master
CREATE TABLE dbo.supplier (
    id              BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_supplier PRIMARY KEY,
    code            VARCHAR(30)    NOT NULL CONSTRAINT uq_supplier_code UNIQUE,
    name            NVARCHAR(200)  NOT NULL,
    pan_vat_no      VARCHAR(9)     NOT NULL CONSTRAINT uq_supplier_pan UNIQUE,
    dda_license_no  NVARCHAR(50)   NULL,
    address         NVARCHAR(300)  NULL,
    phone           VARCHAR(20)    NULL,
    email           VARCHAR(254)   NULL,
    contact_person  NVARCHAR(100)  NULL,
    is_active       BIT            NOT NULL CONSTRAINT df_supplier_is_active DEFAULT 1,
    version         INT            NOT NULL CONSTRAINT df_supplier_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT ck_supplier_code CHECK (LEN(code) BETWEEN 2 AND 30
        AND REPLACE(code, '-', '') COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^A-Z0-9]%'),
    CONSTRAINT ck_supplier_pan CHECK (LEN(pan_vat_no) = 9
        AND pan_vat_no COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^0-9]%'),
    CONSTRAINT ck_supplier_email CHECK (email IS NULL OR email LIKE '%_@_%._%')
);
CREATE INDEX ix_supplier_name ON dbo.supplier (name);

DENY DELETE ON dbo.supplier TO pp_runtime;      -- deactivate, never delete (GRNs will point here)
-- ---- permissions (ADR-022 P1) ----
INSERT INTO dbo.permission (code, description, created_at, created_by, updated_at, updated_by)
VALUES ('procurement.read',            N'See suppliers, purchase orders and goods receipts',
        SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway'),
       ('procurement.supplier.manage', N'Create and change suppliers (shared by all companies)',
        SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway');

INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM dbo.role r JOIN dbo.permission p ON p.code = 'procurement.read'
WHERE r.code IN ('SYSTEM_ADMIN', 'OWNER', 'BRANCH_MANAGER', 'STAFF');

INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM dbo.role r JOIN dbo.permission p ON p.code = 'procurement.supplier.manage'
WHERE r.code IN ('SYSTEM_ADMIN', 'OWNER', 'BRANCH_MANAGER');
