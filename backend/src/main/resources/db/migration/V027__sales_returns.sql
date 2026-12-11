-- ADR-024: customer returns (credit notes). Supplier returns follow in V028.

-- 1. Ledger: two new movement types (MovementType must match).
ALTER TABLE dbo.stock_ledger DROP CONSTRAINT ck_stock_ledger_type;
ALTER TABLE dbo.stock_ledger DROP CONSTRAINT ck_stock_ledger_direction;
ALTER TABLE dbo.stock_ledger ADD CONSTRAINT ck_stock_ledger_type CHECK (movement_type IN ('OPENING', 'RECEIPT', 'ISSUE',
    'TRANSFER_OUT', 'TRANSFER_IN', 'ADJUSTMENT_IN', 'ADJUSTMENT_OUT', 'CUSTOMER_RETURN', 'SUPPLIER_RETURN'));
ALTER TABLE dbo.stock_ledger ADD CONSTRAINT ck_stock_ledger_direction CHECK (
    (qty_in > 0 AND qty_out = 0 AND movement_type IN ('OPENING', 'RECEIPT', 'TRANSFER_IN', 'ADJUSTMENT_IN', 'CUSTOMER_RETURN'))
    OR (qty_out > 0 AND qty_in = 0 AND movement_type IN ('ISSUE', 'TRANSFER_OUT', 'ADJUSTMENT_OUT', 'SUPPLIER_RETURN')));

-- 2. Credit notes: written once (R5).
CREATE TABLE dbo.sales_return (
    id                BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_sales_return PRIMARY KEY,
    doc_no            NVARCHAR(40)   NOT NULL,
    company_id        BIGINT         NOT NULL,
    branch_id         BIGINT         NOT NULL,
    location_id       BIGINT         NOT NULL CONSTRAINT fk_sales_return_location REFERENCES dbo.location (id),
    sales_invoice_id  BIGINT         NOT NULL CONSTRAINT fk_sales_return_invoice REFERENCES dbo.sales_invoice (id),
    client_ref        VARCHAR(36)    NOT NULL,
    return_date       DATE           NOT NULL,
    reason            NVARCHAR(200)  NOT NULL,
    gross_amount      DECIMAL(19,4)  NOT NULL,
    discount_amount   DECIMAL(19,4)  NOT NULL,
    taxable_amount    DECIMAL(19,4)  NOT NULL,
    exempt_amount     DECIMAL(19,4)  NOT NULL,
    vat_amount        DECIMAL(19,4)  NOT NULL,
    total_amount      DECIMAL(19,4)  NOT NULL,
    cost_amount       DECIMAL(19,4)  NULL,
    overrides_used    NVARCHAR(100)  NULL,
    version           INT            NOT NULL CONSTRAINT df_sales_return_version DEFAULT 0,
    created_at        DATETIME2(3)   NOT NULL,
    created_by        NVARCHAR(100)  NOT NULL,
    updated_at        DATETIME2(3)   NOT NULL,
    updated_by        NVARCHAR(100)  NOT NULL,
    CONSTRAINT uq_sales_return_doc_no UNIQUE (company_id, doc_no),
    CONSTRAINT uq_sales_return_client_ref UNIQUE (location_id, client_ref),      -- R2; also the location FK's index
    CONSTRAINT ck_sales_return_amounts CHECK (gross_amount >= 0 AND discount_amount >= 0 AND taxable_amount >= 0
        AND exempt_amount >= 0 AND vat_amount >= 0 AND total_amount > 0)
);
CREATE INDEX ix_sales_return_invoice ON dbo.sales_return (sales_invoice_id);

CREATE TABLE dbo.sales_return_line (
    id                     BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_sales_return_line PRIMARY KEY,
    sales_return_id        BIGINT         NOT NULL CONSTRAINT fk_sales_return_line_return REFERENCES dbo.sales_return (id),
    line_no                INT            NOT NULL,
    sales_invoice_line_id  BIGINT         NOT NULL CONSTRAINT fk_sales_return_line_invoice_line REFERENCES dbo.sales_invoice_line (id),
    product_id             BIGINT         NOT NULL,
    batch_id               BIGINT         NOT NULL CONSTRAINT fk_sales_return_line_batch REFERENCES dbo.batch (id),
    qty                    DECIMAL(19,4)  NOT NULL,     -- in the invoice line's pack
    base_qty               DECIMAL(19,4)  NOT NULL,
    gross_amount           DECIMAL(19,4)  NOT NULL,
    discount_amount        DECIMAL(19,4)  NOT NULL,
    taxable_amount         DECIMAL(19,4)  NOT NULL,
    vat_amount             DECIMAL(19,4)  NOT NULL,
    net_amount             DECIMAL(19,4)  NOT NULL,
    unit_cost              DECIMAL(19,4)  NULL,
    destination            VARCHAR(12)    NOT NULL,
    to_location_id         BIGINT         NOT NULL CONSTRAINT fk_sales_return_line_to_location REFERENCES dbo.location (id),
    version                INT            NOT NULL CONSTRAINT df_sales_return_line_version DEFAULT 0,
    created_at             DATETIME2(3)   NOT NULL,
    created_by             NVARCHAR(100)  NOT NULL,
    updated_at             DATETIME2(3)   NOT NULL,
    updated_by             NVARCHAR(100)  NOT NULL,
    CONSTRAINT uq_sales_return_line UNIQUE (sales_return_id, line_no),          -- also the return FK's index
    CONSTRAINT ck_sales_return_line_qty CHECK (qty > 0 AND base_qty > 0),
    CONSTRAINT ck_sales_return_line_amounts CHECK (gross_amount >= 0 AND discount_amount >= 0 AND taxable_amount >= 0
        AND vat_amount >= 0 AND net_amount >= 0),
    CONSTRAINT ck_sales_return_line_destination CHECK (destination IN ('RESTOCK', 'QUARANTINE'))
);
CREATE INDEX ix_sales_return_line_invoice_line ON dbo.sales_return_line (sales_invoice_line_id);
CREATE INDEX ix_sales_return_line_batch ON dbo.sales_return_line (batch_id);
CREATE INDEX ix_sales_return_line_to_location ON dbo.sales_return_line (to_location_id);

CREATE TABLE dbo.sales_refund (
    id               BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_sales_refund PRIMARY KEY,
    sales_return_id  BIGINT         NOT NULL CONSTRAINT fk_sales_refund_return REFERENCES dbo.sales_return (id),
    line_no          INT            NOT NULL,
    method           VARCHAR(10)    NOT NULL,
    amount           DECIMAL(19,4)  NOT NULL,
    reference        NVARCHAR(100)  NULL,
    version          INT            NOT NULL CONSTRAINT df_sales_refund_version DEFAULT 0,
    created_at       DATETIME2(3)   NOT NULL,
    created_by       NVARCHAR(100)  NOT NULL,
    updated_at       DATETIME2(3)   NOT NULL,
    updated_by       NVARCHAR(100)  NOT NULL,
    CONSTRAINT uq_sales_refund UNIQUE (sales_return_id, line_no),
    CONSTRAINT ck_sales_refund_method CHECK (method IN ('CASH', 'CARD', 'QR')),
    CONSTRAINT ck_sales_refund_amount CHECK (amount > 0)
);

DENY UPDATE, DELETE ON dbo.sales_return TO pp_runtime;
DENY UPDATE, DELETE ON dbo.sales_return_line TO pp_runtime;
DENY UPDATE, DELETE ON dbo.sales_refund TO pp_runtime;

-- 3. Permission (R8): the roles that sell can take returns; supervisors approve the rest (R3).
INSERT INTO dbo.permission (code, description, created_at, created_by, updated_at, updated_by)
VALUES ('sales.return', N'Take customer returns (issue credit notes)', SYSUTCDATETIME(), N'flyway', SYSUTCDATETIME(), N'flyway');

INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM dbo.role r JOIN dbo.permission p ON p.code = 'sales.return'
WHERE r.code IN ('SYSTEM_ADMIN', 'OWNER', 'BRANCH_MANAGER', 'STAFF', 'CASHIER');