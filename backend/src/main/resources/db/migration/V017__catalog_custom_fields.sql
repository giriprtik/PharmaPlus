-- V017: custom product fields (ADR-020 C20). Definitions are shared like the catalogue; values belong to the product.

CREATE TABLE dbo.product_custom_field (
    id          BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_product_custom_field PRIMARY KEY,
    code        VARCHAR(40)    NOT NULL CONSTRAINT uq_product_custom_field_code UNIQUE,
    name        NVARCHAR(100)  NOT NULL CONSTRAINT uq_product_custom_field_name UNIQUE,   -- case-insensitive (collation)
    field_type  VARCHAR(20)    NOT NULL,
    options     NVARCHAR(4000) NULL,          -- SELECT only: one option per line
    is_required BIT            NOT NULL CONSTRAINT df_product_custom_field_is_required DEFAULT 0,
    sort_order  SMALLINT       NOT NULL CONSTRAINT df_product_custom_field_sort_order DEFAULT 0,
    is_active   BIT            NOT NULL CONSTRAINT df_product_custom_field_is_active DEFAULT 1,
    version     INT            NOT NULL CONSTRAINT df_product_custom_field_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT ck_product_custom_field_code CHECK (LEN(code) BETWEEN 2 AND 40
        AND REPLACE(code, '_', '') COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^A-Z0-9]%'),
    CONSTRAINT ck_product_custom_field_type CHECK (field_type IN ('TEXT', 'NUMBER', 'BOOLEAN', 'DATE', 'SELECT')),
    -- field_type is NOT NULL, so neither branch can be UNKNOWN (standards: NULL-safe CHECKs)
    CONSTRAINT ck_product_custom_field_options CHECK ((field_type = 'SELECT' AND options IS NOT NULL AND LEN(options) > 0)
                                                    OR (field_type <> 'SELECT' AND options IS NULL)),
    CONSTRAINT ck_product_custom_field_sort_order CHECK (sort_order BETWEEN 0 AND 999)
);

CREATE TABLE dbo.product_custom_value (
    id          BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_product_custom_value PRIMARY KEY,
    product_id  BIGINT        NOT NULL CONSTRAINT fk_product_custom_value_product REFERENCES dbo.product (id),
    field_id    BIGINT        NOT NULL CONSTRAINT fk_product_custom_value_field REFERENCES dbo.product_custom_field (id),
    value       NVARCHAR(500) NOT NULL,
    version     INT           NOT NULL CONSTRAINT df_product_custom_value_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT uq_product_custom_value UNIQUE (product_id, field_id),
    CONSTRAINT ck_product_custom_value_value CHECK (LEN(value) > 0)
);

-- FK columns are indexed (standards §1). product_id is covered by uq_product_custom_value (product_id, field_id).
CREATE INDEX ix_product_custom_value_field ON dbo.product_custom_value (field_id);

-- Definitions are retired by deactivation, never deleted (values point at them). Values are replaced with the product.
DENY DELETE ON dbo.product_custom_field TO pp_runtime;