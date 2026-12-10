-- ADR-023: retail sales invoices. Never updated or deleted (S9). Every decimal DECIMAL(19,4) (standards §1).
CREATE TABLE dbo.sales_invoice (
    id                 BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_sales_invoice PRIMARY KEY,
    doc_no             NVARCHAR(50)   NOT NULL,
    company_id         BIGINT         NOT NULL CONSTRAINT fk_sales_invoice_company REFERENCES dbo.company (id),
    branch_id          BIGINT         NOT NULL CONSTRAINT fk_sales_invoice_branch REFERENCES dbo.branch (id),
    location_id        BIGINT         NOT NULL CONSTRAINT fk_sales_invoice_location REFERENCES dbo.location (id),
    client_ref         VARCHAR(36)    NOT NULL,          -- POS cart UUID (S2)
    invoice_date       DATE           NOT NULL,          -- Nepal date
    customer_name      NVARCHAR(150)  NULL,
    customer_pan       VARCHAR(9)     NULL,
    prescriber_name    NVARCHAR(150)  NULL,
    prescriber_nmc_no  VARCHAR(20)    NULL,
    patient_name       NVARCHAR(150)  NULL,
    vat_rate           DECIMAL(19,4)  NOT NULL,
    gross_amount       DECIMAL(19,4)  NOT NULL,          -- at MRP
    discount_amount    DECIMAL(19,4)  NOT NULL,
    taxable_amount     DECIMAL(19,4)  NOT NULL,
    exempt_amount      DECIMAL(19,4)  NOT NULL,
    vat_amount         DECIMAL(19,4)  NOT NULL,
    total_amount       DECIMAL(19,4)  NOT NULL,          -- = taxable + vat + exempt
    paid_amount        DECIMAL(19,4)  NOT NULL,
    change_amount      DECIMAL(19,4)  NOT NULL,
    cost_amount        DECIMAL(19,4)  NULL,              -- NULL if any batch had no cost (F85)
    overrides_used     NVARCHAR(100)  NULL,              -- e.g. "DISCOUNT_ABOVE_LIMIT,BELOW_COST_SALE"
    version            INT            NOT NULL CONSTRAINT df_sales_invoice_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT ck_sales_invoice_pan CHECK (customer_pan IS NULL
        OR (LEN(customer_pan) = 9 AND customer_pan COLLATE Latin1_General_100_BIN2 NOT LIKE '%[^0-9]%')),
    CONSTRAINT ck_sales_invoice_amounts CHECK (gross_amount >= 0 AND discount_amount >= 0 AND vat_amount >= 0
        AND total_amount >= 0 AND paid_amount >= total_amount AND change_amount >= 0)
);
CREATE UNIQUE INDEX uq_sales_invoice_company_doc_no ON dbo.sales_invoice (company_id, doc_no);
CREATE UNIQUE INDEX uq_sales_invoice_location_client_ref ON dbo.sales_invoice (location_id, client_ref);
CREATE INDEX ix_sales_invoice_location_date ON dbo.sales_invoice (location_id, invoice_date);
CREATE INDEX ix_sales_invoice_branch ON dbo.sales_invoice (branch_id);

CREATE TABLE dbo.sales_invoice_line (
    id                    BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_sales_invoice_line PRIMARY KEY,
    sales_invoice_id      BIGINT         NOT NULL CONSTRAINT fk_sales_invoice_line_invoice REFERENCES dbo.sales_invoice (id),
    line_no               INT            NOT NULL,
    product_id            BIGINT         NOT NULL CONSTRAINT fk_sales_invoice_line_product REFERENCES dbo.product (id),
    pack_unit_id          BIGINT         NOT NULL CONSTRAINT fk_sales_invoice_line_pack REFERENCES dbo.pack_unit (id),
    pack_name             NVARCHAR(40)   NOT NULL,
    pack_size             DECIMAL(19,4)  NOT NULL,
    batch_id              BIGINT         NOT NULL CONSTRAINT fk_sales_invoice_line_batch REFERENCES dbo.batch (id),
    batch_no              VARCHAR(30)    NOT NULL,
    expiry_date           DATE           NULL,
    qty                   DECIMAL(19,4)  NOT NULL,       -- packs
    base_qty              DECIMAL(19,4)  NOT NULL,       -- base units issued
    unit_price            DECIMAL(19,4)  NOT NULL,       -- per pack, at MRP (VAT incl.)
    gross_amount          DECIMAL(19,4)  NOT NULL,
    discount_percent      DECIMAL(19,4)  NOT NULL,
    discount_amount       DECIMAL(19,4)  NOT NULL,
    vatable               BIT            NOT NULL,
    taxable_amount        DECIMAL(19,4)  NOT NULL,
    vat_amount            DECIMAL(19,4)  NOT NULL,
    net_amount            DECIMAL(19,4)  NOT NULL,       -- what the customer pays for this line (VAT incl.)
    unit_cost             DECIMAL(19,4)  NULL,           -- per base unit (batch cost at sale)
    cost_amount           DECIMAL(19,4)  NULL,
    prescription_required BIT            NOT NULL,
    version               INT            NOT NULL CONSTRAINT df_sales_invoice_line_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT uq_sales_invoice_line_no UNIQUE (sales_invoice_id, line_no),
    CONSTRAINT ck_sales_invoice_line_qty CHECK (qty > 0 AND base_qty > 0 AND pack_size > 0),
    CONSTRAINT ck_sales_invoice_line_amounts CHECK (unit_price >= 0 AND gross_amount >= 0 AND discount_amount >= 0
        AND discount_percent BETWEEN 0 AND 100 AND vat_amount >= 0 AND net_amount >= 0)
);
CREATE INDEX ix_sales_invoice_line_product ON dbo.sales_invoice_line (product_id);
CREATE INDEX ix_sales_invoice_line_pack ON dbo.sales_invoice_line (pack_unit_id);
CREATE INDEX ix_sales_invoice_line_batch ON dbo.sales_invoice_line (batch_id);

CREATE TABLE dbo.sales_payment (
    id               BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_sales_payment PRIMARY KEY,
    sales_invoice_id BIGINT         NOT NULL CONSTRAINT fk_sales_payment_invoice REFERENCES dbo.sales_invoice (id),
    line_no          INT            NOT NULL,
    method           VARCHAR(10)    NOT NULL,
    amount           DECIMAL(19,4)  NOT NULL,
    reference        NVARCHAR(100)  NULL,             -- card slip / QR transaction id
    version          INT            NOT NULL CONSTRAINT df_sales_payment_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT uq_sales_payment_line_no UNIQUE (sales_invoice_id, line_no),
    CONSTRAINT ck_sales_payment_method CHECK (method IN ('CASH', 'CARD', 'QR')),
    CONSTRAINT ck_sales_payment_amount CHECK (amount > 0)
);

-- S9: an issued invoice is final
DENY UPDATE, DELETE ON dbo.sales_invoice TO pp_runtime;
DENY UPDATE, DELETE ON dbo.sales_invoice_line TO pp_runtime;
DENY UPDATE, DELETE ON dbo.sales_payment TO pp_runtime;

-- ---- permissions (S10) ----
INSERT INTO dbo.permission (code, description, created_at, created_by, updated_at, updated_by)
VALUES ('sales.sell', N'Sell at the counter (issue sales invoices)',
        SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway'),
       ('sales.read', N'See sales invoices',
        SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway');

INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM dbo.role r JOIN dbo.permission p ON p.code IN ('sales.sell', 'sales.read')
WHERE r.code IN ('SYSTEM_ADMIN', 'OWNER', 'BRANCH_MANAGER', 'STAFF', 'CASHIER');