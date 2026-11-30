-- V004: identity: users, roles, permissions, and role grants scoped to company/branch/location.
-- Follows docs/code-guide/standards.md section 1. Columns marked (base) match BaseEntity.
-- No users are created here: the first admin is bootstrapped from environment variables (Step 4, File 12).

-- ---------------------------------------------------------------------------
-- app_user ("user" is a reserved word in SQL Server)
-- ---------------------------------------------------------------------------
CREATE TABLE dbo.app_user (
    id                    BIGINT IDENTITY(1,1) NOT NULL,                                     -- (base)
    username              VARCHAR(50)    NOT NULL,     -- always lower case, normalised by the app
    display_name          NVARCHAR(100)  NOT NULL,
    email                 VARCHAR(254)   NULL,
    password_hash         VARCHAR(255)   NOT NULL,     -- e.g. {bcrypt}$2a$12$...: NEVER a password
    must_change_password  BIT            NOT NULL CONSTRAINT df_app_user_must_change_password DEFAULT 1,
    failed_login_count    INT            NOT NULL CONSTRAINT df_app_user_failed_login_count   DEFAULT 0,
    locked_until          DATETIME2(3)   NULL,         -- set by the lockout rule (File 7)
    last_login_at         DATETIME2(3)   NULL,
    password_changed_at   DATETIME2(3)   NULL,
    is_active             BIT            NOT NULL CONSTRAINT df_app_user_is_active DEFAULT 1,
    version               INT            NOT NULL CONSTRAINT df_app_user_version   DEFAULT 0,   -- (base)
    created_at            DATETIME2(3)   NOT NULL,                                          -- (base)
    created_by            NVARCHAR(100)  NOT NULL,                                          -- (base)
    updated_at            DATETIME2(3)   NOT NULL,                                          -- (base)
    updated_by            NVARCHAR(100)  NOT NULL,                                          -- (base)
    CONSTRAINT pk_app_user PRIMARY KEY CLUSTERED (id),
    CONSTRAINT uq_app_user_username UNIQUE (username),
    CONSTRAINT ck_app_user_username CHECK (LEN(username) >= 3
        AND username COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^a-z0-9._-]%'),
    CONSTRAINT ck_app_user_failed_login_count CHECK (failed_login_count >= 0)
);

-- ---------------------------------------------------------------------------
-- permission: fixed catalog, seeded below; code checks these strings
-- ---------------------------------------------------------------------------
CREATE TABLE dbo.permission (
    id           BIGINT IDENTITY(1,1) NOT NULL,
    code         VARCHAR(100)   NOT NULL,          -- e.g. organization.branch.manage
    description  NVARCHAR(200)  NOT NULL,
    version      INT            NOT NULL CONSTRAINT df_permission_version DEFAULT 0,
    created_at   DATETIME2(3)   NOT NULL,
    created_by   NVARCHAR(100)  NOT NULL,
    updated_at   DATETIME2(3)   NOT NULL,
    updated_by   NVARCHAR(100)  NOT NULL,
    CONSTRAINT pk_permission PRIMARY KEY CLUSTERED (id),
    CONSTRAINT uq_permission_code UNIQUE (code),
    CONSTRAINT ck_permission_code CHECK (code COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^a-z0-9._]%')
);

-- ---------------------------------------------------------------------------
-- role: a named bundle of permissions
-- ---------------------------------------------------------------------------
CREATE TABLE dbo.role (
    id           BIGINT IDENTITY(1,1) NOT NULL,
    code         VARCHAR(20)    NOT NULL,          -- same rule as all business codes
    name         NVARCHAR(100)  NOT NULL,
    is_system    BIT            NOT NULL CONSTRAINT df_role_is_system DEFAULT 0,   -- seeded: can't be renamed/disabled
    is_active    BIT            NOT NULL CONSTRAINT df_role_is_active DEFAULT 1,
    version      INT            NOT NULL CONSTRAINT df_role_version   DEFAULT 0,
    created_at   DATETIME2(3)   NOT NULL,
    created_by   NVARCHAR(100)  NOT NULL,
    updated_at   DATETIME2(3)   NOT NULL,
    updated_by   NVARCHAR(100)  NOT NULL,
    CONSTRAINT pk_role PRIMARY KEY CLUSTERED (id),
    CONSTRAINT uq_role_code UNIQUE (code),
    CONSTRAINT ck_role_code CHECK (LEN(code) >= 2
        AND code COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^A-Z0-9_-]%')
);

-- ---------------------------------------------------------------------------
-- role_permission: pure link table (two FKs, composite PK)
-- ---------------------------------------------------------------------------
CREATE TABLE dbo.role_permission (
    role_id        BIGINT NOT NULL,
    permission_id  BIGINT NOT NULL,
    CONSTRAINT pk_role_permission PRIMARY KEY CLUSTERED (role_id, permission_id),   -- also the role_id FK index
    CONSTRAINT fk_role_permission_role       FOREIGN KEY (role_id)       REFERENCES dbo.role (id),
    CONSTRAINT fk_role_permission_permission FOREIGN KEY (permission_id) REFERENCES dbo.permission (id)
);
CREATE INDEX ix_role_permission_permission ON dbo.role_permission (permission_id);

-- ---------------------------------------------------------------------------
-- user_role_scope: "user U has role R at scope S", revocable but never deleted
--   GLOBAL   = company_id, branch_id, location_id all NULL
--   COMPANY  = only company_id set   (role applies to the company and everything under it)
--   BRANCH   = only branch_id set
--   LOCATION = only location_id set
-- ---------------------------------------------------------------------------
CREATE TABLE dbo.user_role_scope (
    id           BIGINT IDENTITY(1,1) NOT NULL,
    user_id      BIGINT         NOT NULL,
    role_id      BIGINT         NOT NULL,
    company_id   BIGINT         NULL,
    branch_id    BIGINT         NULL,
    location_id  BIGINT         NULL,
    revoked_at   DATETIME2(3)   NULL,
    revoked_by   NVARCHAR(100)  NULL,
    version      INT            NOT NULL CONSTRAINT df_user_role_scope_version DEFAULT 0,
    created_at   DATETIME2(3)   NOT NULL,
    created_by   NVARCHAR(100)  NOT NULL,      -- who granted it
    updated_at   DATETIME2(3)   NOT NULL,
    updated_by   NVARCHAR(100)  NOT NULL,
    CONSTRAINT pk_user_role_scope PRIMARY KEY CLUSTERED (id),
    CONSTRAINT fk_user_role_scope_user     FOREIGN KEY (user_id)     REFERENCES dbo.app_user (id),
    CONSTRAINT fk_user_role_scope_role     FOREIGN KEY (role_id)     REFERENCES dbo.role (id),
    CONSTRAINT fk_user_role_scope_company  FOREIGN KEY (company_id)  REFERENCES dbo.company (id),
    CONSTRAINT fk_user_role_scope_branch   FOREIGN KEY (branch_id)   REFERENCES dbo.branch (id),
    CONSTRAINT fk_user_role_scope_location FOREIGN KEY (location_id) REFERENCES dbo.location (id),
    -- At most one scope column set (all NULL = GLOBAL).
    CONSTRAINT ck_user_role_scope_single_scope CHECK (
          (CASE WHEN company_id  IS NULL THEN 0 ELSE 1 END)
        + (CASE WHEN branch_id   IS NULL THEN 0 ELSE 1 END)
        + (CASE WHEN location_id IS NULL THEN 0 ELSE 1 END) <= 1),
    -- Revoked rows record who revoked them; active rows have neither.
    CONSTRAINT ck_user_role_scope_revocation CHECK (
           (revoked_at IS NULL AND revoked_by IS NULL)
        OR (revoked_at IS NOT NULL AND revoked_by IS NOT NULL))
);

-- The same active grant can't exist twice. Revoked history rows are not counted (filtered index).
-- SQL Server unique indexes treat NULLs as equal, so a GLOBAL grant (all NULL scope) is also unique.
CREATE UNIQUE INDEX uq_user_role_scope_active
    ON dbo.user_role_scope (user_id, role_id, company_id, branch_id, location_id)
    WHERE revoked_at IS NULL;

-- FK indexes (user_id is covered by uq_user_role_scope_active, which starts with it)
CREATE INDEX ix_user_role_scope_role     ON dbo.user_role_scope (role_id);
CREATE INDEX ix_user_role_scope_company  ON dbo.user_role_scope (company_id)  WHERE company_id  IS NOT NULL;
CREATE INDEX ix_user_role_scope_branch   ON dbo.user_role_scope (branch_id)   WHERE branch_id   IS NOT NULL;
CREATE INDEX ix_user_role_scope_location ON dbo.user_role_scope (location_id) WHERE location_id IS NOT NULL;

-- ---------------------------------------------------------------------------
-- Seed: permission catalog (grows as each module is built)
-- ---------------------------------------------------------------------------
INSERT INTO dbo.permission (code, description, created_at, created_by, updated_at, updated_by)
SELECT code, description, SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway'
FROM (VALUES
    ('organization.read',            N'View companies, branches and locations'),
    ('organization.company.manage',  N'Create and edit companies'),
    ('organization.branch.manage',   N'Create and edit branches'),
    ('organization.location.manage', N'Create and edit locations'),
    ('identity.user.read',           N'View users and their role assignments'),
    ('identity.user.manage',         N'Create users, reset passwords, grant and revoke roles'),
    ('system.health.details',        N'See detailed health and diagnostics')
) AS p(code, description);

-- ---------------------------------------------------------------------------
-- Seed: system roles (more are added as modules arrive; see follow-up Q13)
-- ---------------------------------------------------------------------------
INSERT INTO dbo.role (code, name, is_system, created_at, created_by, updated_at, updated_by)
SELECT code, name, 1, SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway'
FROM (VALUES
    ('SYSTEM_ADMIN',   N'System administrator'),
    ('OWNER',          N'Owner / management'),
    ('BRANCH_MANAGER', N'Branch manager'),
    ('STAFF',          N'Staff (read-only master data)')
) AS r(code, name);

INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM dbo.role r
JOIN dbo.permission p ON
       (r.code = 'SYSTEM_ADMIN')                                             -- everything
    OR (r.code = 'OWNER'          AND p.code <> 'system.health.details')
    OR (r.code = 'BRANCH_MANAGER' AND p.code IN ('organization.read', 'organization.location.manage', 'identity.user.read'))
    OR (r.code = 'STAFF'          AND p.code IN ('organization.read'));

-- ---------------------------------------------------------------------------
-- Users, roles, permissions and grants are never deleted: deactivate / revoke instead.
-- (role_permission rows may be removed when an admin edits a role's permissions.)
-- ---------------------------------------------------------------------------
DENY DELETE ON dbo.app_user        TO pp_runtime;
DENY DELETE ON dbo.permission      TO pp_runtime;
DENY DELETE ON dbo.role            TO pp_runtime;
DENY DELETE ON dbo.user_role_scope TO pp_runtime;