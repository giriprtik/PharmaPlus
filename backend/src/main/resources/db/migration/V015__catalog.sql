-- V015: product catalogue (ADR-020). One catalogue per installation, shared by all companies.

-- ---- units of measure (seeded, extendable) ----
CREATE TABLE dbo.unit_of_measure (
    id         BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_unit_of_measure PRIMARY KEY,
    code       VARCHAR(20)   NOT NULL CONSTRAINT uq_unit_of_measure_code UNIQUE,
    name       NVARCHAR(50)  NOT NULL,
    is_active  BIT           NOT NULL CONSTRAINT df_unit_of_measure_is_active DEFAULT 1,
    version    INT           NOT NULL CONSTRAINT df_unit_of_measure_version DEFAULT 0,
    created_at DATETIME2(3)  NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3)  NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT ck_unit_of_measure_code CHECK (LEN(code) BETWEEN 1 AND 20
        AND REPLACE(code, '_', '') COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^A-Z0-9]%')
);

INSERT INTO dbo.unit_of_measure (code, name, created_at, created_by, updated_at, updated_by)
SELECT v.code, v.name, SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway'
FROM (VALUES
    -- Generic counting/measuring units only. Item names (diaper, pad) count in PIECE;
    -- pack names (strip, box, pack of 10) are pack units on each product. Add more units only when truly missing.
    ('TABLET', N'Tablet'), ('CAPSULE', N'Capsule'), ('PIECE', N'Piece'), ('PAIR', N'Pair'),
    ('SACHET', N'Sachet'), ('VIAL', N'Vial'), ('AMPOULE', N'Ampoule'), ('BOTTLE', N'Bottle'),
    ('TUBE', N'Tube'), ('ROLL', N'Roll'), ('KIT', N'Kit'), ('DOSE', N'Dose'),
    ('ML', N'Millilitre'), ('L', N'Litre'), ('G', N'Gram'), ('KG', N'Kilogram'), ('METRE', N'Metre')
) AS v (code, name);

-- ---- category tree (≤ 3 levels, checked in Java) ----
CREATE TABLE dbo.product_category (
    id         BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_product_category PRIMARY KEY,
    parent_id  BIGINT        NULL CONSTRAINT fk_product_category_product_category REFERENCES dbo.product_category (id),
    code       VARCHAR(30)   NOT NULL CONSTRAINT uq_product_category_code UNIQUE,
    name       NVARCHAR(100) NOT NULL,
    is_active  BIT           NOT NULL CONSTRAINT df_product_category_is_active DEFAULT 1,
    version    INT           NOT NULL CONSTRAINT df_product_category_version DEFAULT 0,
    created_at DATETIME2(3)  NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3)  NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT ck_product_category_code CHECK (LEN(code) BETWEEN 2 AND 30
        AND REPLACE(code, '-', '') COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^A-Z0-9]%'),
    CONSTRAINT ck_product_category_not_own_parent CHECK (parent_id IS NULL OR parent_id <> id)
);
CREATE INDEX ix_product_category_parent ON dbo.product_category (parent_id);

-- Starter categories: one per item group, top level only. Clients rename, extend and nest them freely (≤ 3 levels).
INSERT INTO dbo.product_category (code, name, created_at, created_by, updated_at, updated_by)
SELECT v.code, v.name, SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway'
FROM (VALUES
    ('MEDICINES', N'Medicines'), ('SUPPLEMENTS', N'Supplements & nutrition'),
    ('MEDICAL-DEVICES', N'Medical devices'), ('MEDICAL-SUPPLIES', N'Medical supplies'),
    ('PERSONAL-CARE', N'Personal care & hygiene'), ('COSMETICS', N'Cosmetics'),
    ('BABY-CARE', N'Baby care'), ('GENERAL', N'General')
) AS v (code, name);

-- ---- manufacturers and generics ----
CREATE TABLE dbo.manufacturer (
    id         BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_manufacturer PRIMARY KEY,
    code       VARCHAR(30)   NOT NULL CONSTRAINT uq_manufacturer_code UNIQUE,
    name       NVARCHAR(150) NOT NULL,
    country    NVARCHAR(60)  NULL,
    is_active  BIT           NOT NULL CONSTRAINT df_manufacturer_is_active DEFAULT 1,
    version    INT           NOT NULL CONSTRAINT df_manufacturer_version DEFAULT 0,
    created_at DATETIME2(3)  NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3)  NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT ck_manufacturer_code CHECK (LEN(code) BETWEEN 2 AND 30
        AND REPLACE(code, '-', '') COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^A-Z0-9]%')
);

CREATE TABLE dbo.generic (
    id         BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_generic PRIMARY KEY,
    code       VARCHAR(30)   NOT NULL CONSTRAINT uq_generic_code UNIQUE,
    name       NVARCHAR(150) NOT NULL CONSTRAINT uq_generic_name UNIQUE,     -- case-insensitive (database collation)
    is_active  BIT           NOT NULL CONSTRAINT df_generic_is_active DEFAULT 1,
    version    INT           NOT NULL CONSTRAINT df_generic_version DEFAULT 0,
    created_at DATETIME2(3)  NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3)  NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT ck_generic_code CHECK (LEN(code) BETWEEN 2 AND 30
        AND REPLACE(code, '-', '') COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^A-Z0-9]%')
);

-- ---- products ----
CREATE TABLE dbo.product (
    id                    BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_product PRIMARY KEY,
    code                  VARCHAR(30)   NOT NULL CONSTRAINT uq_product_code UNIQUE,
    name                  NVARCHAR(200) NOT NULL,
    local_name            NVARCHAR(200) NULL,
    kind                  VARCHAR(30)   NOT NULL,
    category_id           BIGINT        NULL CONSTRAINT fk_product_product_category REFERENCES dbo.product_category (id),
    manufacturer_id       BIGINT        NULL CONSTRAINT fk_product_manufacturer REFERENCES dbo.manufacturer (id),
    dosage_form           VARCHAR(30)   NULL,
    strength_text         NVARCHAR(60)  NULL,                 -- as printed, e.g. "500 mg", "250 mg/5 ml"
    base_unit_id          BIGINT        NOT NULL CONSTRAINT fk_product_unit_of_measure REFERENCES dbo.unit_of_measure (id),
    vat_category          VARCHAR(30)   NOT NULL,
    prescription_required BIT           NOT NULL CONSTRAINT df_product_prescription_required DEFAULT 0,
    controlled_class      VARCHAR(30)   NOT NULL CONSTRAINT df_product_controlled_class DEFAULT 'NONE',
    expiry_tracked        BIT           NOT NULL CONSTRAINT df_product_expiry_tracked DEFAULT 1,
    dda_registration_no   VARCHAR(40)   NULL,
    hs_code               VARCHAR(12)   NULL,
    is_active             BIT           NOT NULL CONSTRAINT df_product_is_active DEFAULT 1,
    version               INT           NOT NULL CONSTRAINT df_product_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT ck_product_code CHECK (LEN(code) BETWEEN 2 AND 30
        AND REPLACE(code, '-', '') COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^A-Z0-9]%'),
    CONSTRAINT ck_product_kind CHECK (kind IN ('MEDICINE', 'SUPPLEMENT', 'MEDICAL_DEVICE', 'MEDICAL_SUPPLY',
        'PERSONAL_CARE', 'COSMETIC', 'BABY_CARE', 'GENERAL')),
    CONSTRAINT ck_product_dosage_form CHECK (dosage_form IN ('TABLET', 'CAPSULE', 'SYRUP', 'SUSPENSION', 'POWDER',
        'GRANULES', 'SACHET', 'LOZENGE', 'INJECTION', 'INFUSION', 'DROPS', 'CREAM', 'OINTMENT', 'GEL', 'LOTION',
        'SPRAY', 'INHALER', 'SUPPOSITORY', 'PATCH', 'SOLUTION', 'OTHER')),
    CONSTRAINT ck_product_dosage_form_kind CHECK (dosage_form IS NULL OR kind IN ('MEDICINE', 'SUPPLEMENT')),
    CONSTRAINT ck_product_vat_category CHECK (vat_category IN ('EXEMPT', 'STANDARD')),
    CONSTRAINT ck_product_controlled_class CHECK (controlled_class IN ('NONE', 'PSYCHOTROPIC', 'NARCOTIC')),
    -- prescription-only and controlled class make sense for medicines only (ADR-020 C5)
    CONSTRAINT ck_product_medicine_only CHECK (kind = 'MEDICINE' OR (prescription_required = 0 AND controlled_class = 'NONE')),
    CONSTRAINT ck_product_hs_code CHECK (hs_code IS NULL OR hs_code COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^0-9.]%')
);
CREATE INDEX ix_product_category     ON dbo.product (category_id);
CREATE INDEX ix_product_manufacturer ON dbo.product (manufacturer_id);
CREATE INDEX ix_product_base_unit    ON dbo.product (base_unit_id);
CREATE INDEX ix_product_name         ON dbo.product (name);

-- ---- composition (medicines; optional for supplements) ----
CREATE TABLE dbo.product_ingredient (
    id             BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_product_ingredient PRIMARY KEY,
    product_id     BIGINT        NOT NULL CONSTRAINT fk_product_ingredient_product REFERENCES dbo.product (id),
    generic_id     BIGINT        NOT NULL CONSTRAINT fk_product_ingredient_generic REFERENCES dbo.generic (id),
    strength_value DECIMAL(19,4) NULL,
    strength_unit  VARCHAR(10)   NULL,
    sort_order     TINYINT       NOT NULL,
    version        INT           NOT NULL CONSTRAINT df_product_ingredient_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT uq_product_ingredient_product_generic UNIQUE (product_id, generic_id),
        CONSTRAINT ck_product_ingredient_strength CHECK ((strength_value IS NULL AND strength_unit IS NULL)
        OR (strength_value IS NOT NULL AND strength_value > 0 AND strength_unit IS NOT NULL
            AND strength_unit IN ('MG', 'MCG', 'G', 'ML', 'IU', 'PERCENT', 'MG_PER_ML')))
);
CREATE INDEX ix_product_ingredient_generic ON dbo.product_ingredient (generic_id);

-- ---- pack units: how it's bought and sold, in base units ----
CREATE TABLE dbo.pack_unit (
    id                  BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_pack_unit PRIMARY KEY,
    product_id          BIGINT        NOT NULL CONSTRAINT fk_pack_unit_product REFERENCES dbo.product (id),
    name                NVARCHAR(40)  NOT NULL,
    base_qty            DECIMAL(19,4) NOT NULL,
    is_base             BIT           NOT NULL CONSTRAINT df_pack_unit_is_base DEFAULT 0,
    sellable            BIT           NOT NULL CONSTRAINT df_pack_unit_sellable DEFAULT 1,
    purchasable         BIT           NOT NULL CONSTRAINT df_pack_unit_purchasable DEFAULT 1,
    is_default_sale     BIT           NOT NULL CONSTRAINT df_pack_unit_is_default_sale DEFAULT 0,
    is_default_purchase BIT           NOT NULL CONSTRAINT df_pack_unit_is_default_purchase DEFAULT 0,
    is_active           BIT           NOT NULL CONSTRAINT df_pack_unit_is_active DEFAULT 1,
    version             INT           NOT NULL CONSTRAINT df_pack_unit_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT uq_pack_unit_product_name UNIQUE (product_id, name),
    CONSTRAINT ck_pack_unit_base_qty CHECK (base_qty >= 1 AND base_qty = FLOOR(base_qty)),     -- whole numbers (C8)
    CONSTRAINT ck_pack_unit_base_is_one CHECK (is_base = 0 OR base_qty = 1),
    CONSTRAINT ck_pack_unit_defaults_usable CHECK ((is_default_sale = 0 OR sellable = 1)
        AND (is_default_purchase = 0 OR purchasable = 1))
);
CREATE UNIQUE INDEX uq_pack_unit_one_base            ON dbo.pack_unit (product_id) WHERE is_base = 1;
CREATE UNIQUE INDEX uq_pack_unit_one_default_sale     ON dbo.pack_unit (product_id) WHERE is_default_sale = 1;
CREATE UNIQUE INDEX uq_pack_unit_one_default_purchase ON dbo.pack_unit (product_id) WHERE is_default_purchase = 1;

-- ---- barcodes: point to a pack, unique installation-wide ----
CREATE TABLE dbo.barcode (
    id           BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_barcode PRIMARY KEY,
    code         VARCHAR(50)  NOT NULL CONSTRAINT uq_barcode_code UNIQUE,
    pack_unit_id BIGINT       NOT NULL CONSTRAINT fk_barcode_pack_unit REFERENCES dbo.pack_unit (id),
    version      INT          NOT NULL CONSTRAINT df_barcode_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT ck_barcode_code CHECK (LEN(code) BETWEEN 4 AND 50
        AND code COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^A-Z0-9]%')
);
CREATE INDEX ix_barcode_pack_unit ON dbo.barcode (pack_unit_id);

-- ---- masters are never deleted (deactivate instead); composition rows and barcodes are replaced in product edits ----
DENY DELETE ON dbo.unit_of_measure  TO pp_runtime;
DENY DELETE ON dbo.product_category TO pp_runtime;
DENY DELETE ON dbo.manufacturer     TO pp_runtime;
DENY DELETE ON dbo.generic          TO pp_runtime;
DENY DELETE ON dbo.product          TO pp_runtime;
DENY DELETE ON dbo.pack_unit        TO pp_runtime;

-- ---- permissions ----
INSERT INTO dbo.permission (code, description, created_at, created_by, updated_at, updated_by)
VALUES ('catalog.read',   N'See products, generics, manufacturers, categories, units and barcodes',
        SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway'),
       ('catalog.manage', N'Create and change products and catalogue masters (shared by all companies)',
        SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway');

INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM dbo.role r JOIN dbo.permission p ON p.code = 'catalog.read'
WHERE r.code IN ('SYSTEM_ADMIN', 'OWNER', 'BRANCH_MANAGER', 'STAFF', 'CASHIER');

INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM dbo.role r JOIN dbo.permission p ON p.code = 'catalog.manage'
WHERE r.code IN ('SYSTEM_ADMIN', 'OWNER');