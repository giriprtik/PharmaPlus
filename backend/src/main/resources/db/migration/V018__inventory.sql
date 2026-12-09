-- V018: stock engine (ADR-021). Quantities in base units, DECIMAL(19,4).
-- The ledger is append-only; stock_balance is a projection of it, updated in the same transaction.

-- ---- batches ----
CREATE TABLE dbo.batch (
    id             BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_batch PRIMARY KEY,
    product_id     BIGINT       NOT NULL CONSTRAINT fk_batch_product REFERENCES dbo.product (id),
    batch_no       VARCHAR(30)  NOT NULL,                 -- normalised: trimmed, upper-case
    is_auto_number BIT          NOT NULL CONSTRAINT df_batch_is_auto_number DEFAULT 0,   -- S7: generated, not from the supplier
    expiry_date    DATE         NULL,                     -- required when the product tracks expiry (service rule)
    mfg_date       DATE         NULL,
    status         VARCHAR(20)  NOT NULL CONSTRAINT df_batch_status DEFAULT 'AVAILABLE',  -- "expired" is derived, never stored (S6)
    version    INT          NOT NULL CONSTRAINT df_batch_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT uq_batch_product_batch_no UNIQUE (product_id, batch_no),
    CONSTRAINT uq_batch_id_product UNIQUE (id, product_id),          -- target of the (batch_id, product_id) FKs below
    -- A-Z 0-9 plus - / . (suppliers use them); at least one letter or digit. '-' stripped before [..] (V008 lesson).
    CONSTRAINT ck_batch_batch_no CHECK (LEN(batch_no) BETWEEN 1 AND 30
        AND REPLACE(REPLACE(REPLACE(batch_no, '-', ''), '/', ''), '.', '') COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^A-Z0-9]%'
        AND batch_no COLLATE Latin1_General_100_BIN2 LIKE '%[A-Z0-9]%'),
    CONSTRAINT ck_batch_status CHECK (status IN ('AVAILABLE', 'QUARANTINED', 'RECALLED', 'BLOCKED')),
    CONSTRAINT ck_batch_dates CHECK (mfg_date IS NULL OR expiry_date IS NULL OR mfg_date < expiry_date)
);
CREATE INDEX ix_batch_product_expiry ON dbo.batch (product_id, expiry_date) INCLUDE (status);   -- FEFO order

-- ---- balances: one row per batch x location (S3) ----
CREATE TABLE dbo.stock_balance (
    id           BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_stock_balance PRIMARY KEY,
    location_id  BIGINT        NOT NULL CONSTRAINT fk_stock_balance_location REFERENCES dbo.location (id),
    batch_id     BIGINT        NOT NULL,
    product_id   BIGINT        NOT NULL,                  -- copy of batch.product_id; the composite FK keeps it honest
    qty_on_hand  DECIMAL(19,4) NOT NULL CONSTRAINT df_stock_balance_on_hand DEFAULT 0,
    qty_reserved DECIMAL(19,4) NOT NULL CONSTRAINT df_stock_balance_reserved DEFAULT 0,
    version    INT          NOT NULL CONSTRAINT df_stock_balance_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT fk_stock_balance_batch FOREIGN KEY (batch_id, product_id) REFERENCES dbo.batch (id, product_id),
    CONSTRAINT uq_stock_balance_location_batch UNIQUE (location_id, batch_id),
    CONSTRAINT ck_stock_balance_qty CHECK (qty_on_hand >= 0 AND qty_reserved >= 0 AND qty_reserved <= qty_on_hand)  -- S4
);
CREATE INDEX ix_stock_balance_batch ON dbo.stock_balance (batch_id);
CREATE INDEX ix_stock_balance_product_location ON dbo.stock_balance (product_id, location_id)
    INCLUDE (batch_id, qty_on_hand, qty_reserved);                                                -- on hand per product

-- ---- ledger: append-only history (S2) ----
CREATE TABLE dbo.stock_ledger (
    id            BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_stock_ledger PRIMARY KEY,
    location_id   BIGINT        NOT NULL CONSTRAINT fk_stock_ledger_location REFERENCES dbo.location (id),
    batch_id      BIGINT        NOT NULL,
    product_id    BIGINT        NOT NULL,
    movement_type VARCHAR(20)   NOT NULL,
    qty_in        DECIMAL(19,4) NOT NULL CONSTRAINT df_stock_ledger_qty_in DEFAULT 0,
    qty_out       DECIMAL(19,4) NOT NULL CONSTRAINT df_stock_ledger_qty_out DEFAULT 0,
    balance_after DECIMAL(19,4) NOT NULL,                 -- this batch at this location, after this row
    doc_type      VARCHAR(30)   NOT NULL,                 -- what caused it: OPENING_STOCK, ADJUSTMENT, TRANSFER, …
    doc_id        BIGINT        NULL,
    doc_line_id   BIGINT        NULL,
    reason        NVARCHAR(200) NULL,
    version    INT          NOT NULL CONSTRAINT df_stock_ledger_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT fk_stock_ledger_batch FOREIGN KEY (batch_id, product_id) REFERENCES dbo.batch (id, product_id),
    CONSTRAINT ck_stock_ledger_type CHECK (movement_type IN ('OPENING', 'RECEIPT', 'ISSUE', 'TRANSFER_OUT', 'TRANSFER_IN',
                                                             'ADJUSTMENT_IN', 'ADJUSTMENT_OUT')),
    -- exactly one direction, and it must match the type
    CONSTRAINT ck_stock_ledger_direction CHECK (
        (qty_in > 0 AND qty_out = 0 AND movement_type IN ('OPENING', 'RECEIPT', 'TRANSFER_IN', 'ADJUSTMENT_IN'))
        OR (qty_out > 0 AND qty_in = 0 AND movement_type IN ('ISSUE', 'TRANSFER_OUT', 'ADJUSTMENT_OUT'))),
    CONSTRAINT ck_stock_ledger_balance CHECK (balance_after >= 0)
);
CREATE INDEX ix_stock_ledger_location_batch ON dbo.stock_ledger (location_id, batch_id, id);
CREATE INDEX ix_stock_ledger_batch ON dbo.stock_ledger (batch_id);
CREATE INDEX ix_stock_ledger_product_location ON dbo.stock_ledger (product_id, location_id, id);  -- stock card
CREATE INDEX ix_stock_ledger_doc ON dbo.stock_ledger (doc_type, doc_id);

-- History is never rewritten (S2); batches and balances are never deleted.
DENY UPDATE, DELETE ON dbo.stock_ledger  TO pp_runtime;
DENY DELETE         ON dbo.batch         TO pp_runtime;
DENY DELETE         ON dbo.stock_balance TO pp_runtime;

-- ---- permissions (S12) ----
INSERT INTO dbo.permission (code, description, created_at, created_by, updated_at, updated_by)
VALUES ('inventory.read',   N'See stock on hand, batches, near-expiry stock and stock cards',
        SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway'),
       ('inventory.adjust', N'Enter opening stock and stock adjustments',
        SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway');

INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM dbo.role r JOIN dbo.permission p ON p.code = 'inventory.read'
WHERE r.code IN ('SYSTEM_ADMIN', 'OWNER', 'BRANCH_MANAGER', 'STAFF', 'CASHIER');

INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM dbo.role r JOIN dbo.permission p ON p.code = 'inventory.adjust'
WHERE r.code IN ('SYSTEM_ADMIN', 'OWNER', 'BRANCH_MANAGER');