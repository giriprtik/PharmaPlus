-- V002: organisation master data: company -> branch -> location.
-- Follows docs/code-guide/standards.md section 1. Columns marked (base) match BaseEntity.

-- ---------------------------------------------------------------------------
-- company: the legal entity that issues invoices
-- ---------------------------------------------------------------------------
CREATE TABLE dbo.company (
    id              BIGINT IDENTITY(1,1) NOT NULL,                                   -- (base)
    code            VARCHAR(20)    NOT NULL,
    name            NVARCHAR(200)  NOT NULL,
    legal_name      NVARCHAR(200)  NULL,
    pan_vat_no      VARCHAR(9)     NOT NULL,      -- Nepal PAN: 9 digits (also the VAT number)
    dda_license_no  NVARCHAR(50)   NULL,
    address         NVARCHAR(300)  NULL,
    phone           VARCHAR(20)    NULL,
    email           VARCHAR(254)   NULL,
    is_active       BIT            NOT NULL CONSTRAINT df_company_is_active DEFAULT 1,
    version         INT            NOT NULL CONSTRAINT df_company_version   DEFAULT 0,  -- (base)
    created_at      DATETIME2(3)   NOT NULL,                                        -- (base)
    created_by      NVARCHAR(100)  NOT NULL,                                        -- (base)
    updated_at      DATETIME2(3)   NOT NULL,                                        -- (base)
    updated_by      NVARCHAR(100)  NOT NULL,                                        -- (base)
    CONSTRAINT pk_company PRIMARY KEY CLUSTERED (id),
    CONSTRAINT uq_company_code UNIQUE (code),
    CONSTRAINT uq_company_pan_vat_no UNIQUE (pan_vat_no),
    CONSTRAINT ck_company_code CHECK (LEN(code) >= 2
        AND code COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^A-Z0-9_-]%'),
    CONSTRAINT ck_company_pan_vat_no CHECK (LEN(pan_vat_no) = 9
        AND pan_vat_no COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^0-9]%')
);

-- ---------------------------------------------------------------------------
-- branch: a physical site (pharmacy, warehouse, hospital) with its own DDA licence
-- ---------------------------------------------------------------------------
CREATE TABLE dbo.branch (
    id              BIGINT IDENTITY(1,1) NOT NULL,
    company_id      BIGINT         NOT NULL,
    code            VARCHAR(20)    NOT NULL,
    name            NVARCHAR(200)  NOT NULL,
    dda_license_no  NVARCHAR(50)   NULL,
    address         NVARCHAR(300)  NULL,
    phone           VARCHAR(20)    NULL,
    is_active       BIT            NOT NULL CONSTRAINT df_branch_is_active DEFAULT 1,
    version         INT            NOT NULL CONSTRAINT df_branch_version   DEFAULT 0,
    created_at      DATETIME2(3)   NOT NULL,
    created_by      NVARCHAR(100)  NOT NULL,
    updated_at      DATETIME2(3)   NOT NULL,
    updated_by      NVARCHAR(100)  NOT NULL,
    CONSTRAINT pk_branch PRIMARY KEY CLUSTERED (id),
    CONSTRAINT fk_branch_company FOREIGN KEY (company_id) REFERENCES dbo.company (id),  -- no cascade
    CONSTRAINT uq_branch_company_code UNIQUE (company_id, code),   -- also serves as the FK index
    CONSTRAINT ck_branch_code CHECK (LEN(code) >= 2
        AND code COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^A-Z0-9_-]%')
);

-- ---------------------------------------------------------------------------
-- location: where stock physically sits inside a branch
-- ---------------------------------------------------------------------------
CREATE TABLE dbo.location (
    id              BIGINT IDENTITY(1,1) NOT NULL,
    branch_id       BIGINT         NOT NULL,
    code            VARCHAR(20)    NOT NULL,
    name            NVARCHAR(100)  NOT NULL,
    location_type   VARCHAR(30)    NOT NULL,
    allows_sale     BIT            NOT NULL CONSTRAINT df_location_allows_sale DEFAULT 0,
    is_active       BIT            NOT NULL CONSTRAINT df_location_is_active   DEFAULT 1,
    version         INT            NOT NULL CONSTRAINT df_location_version     DEFAULT 0,
    created_at      DATETIME2(3)   NOT NULL,
    created_by      NVARCHAR(100)  NOT NULL,
    updated_at      DATETIME2(3)   NOT NULL,
    updated_by      NVARCHAR(100)  NOT NULL,
    CONSTRAINT pk_location PRIMARY KEY CLUSTERED (id),
    CONSTRAINT fk_location_branch FOREIGN KEY (branch_id) REFERENCES dbo.branch (id),
    CONSTRAINT uq_location_branch_code UNIQUE (branch_id, code),
    CONSTRAINT ck_location_code CHECK (LEN(code) >= 2
        AND code COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^A-Z0-9_-]%'),
    CONSTRAINT ck_location_type CHECK (location_type IN (
        'WAREHOUSE', 'RETAIL_STORE', 'MAIN_STORE',
        'OPD', 'IPD_WARD', 'ER', 'OT',
        'QUARANTINE', 'DISPOSAL', 'IN_TRANSIT')),
    -- Stock in quarantine, awaiting disposal, or in transit can never be sold from.
    CONSTRAINT ck_location_no_sale_from_blocked CHECK (
        allows_sale = 0 OR location_type NOT IN ('QUARANTINE', 'DISPOSAL', 'IN_TRANSIT'))
);

-- Master data is deactivated (is_active = 0), never deleted: documents will reference these rows.
DENY DELETE ON dbo.company  TO pp_runtime;
DENY DELETE ON dbo.branch   TO pp_runtime;
DENY DELETE ON dbo.location TO pp_runtime;