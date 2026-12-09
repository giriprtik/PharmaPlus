-- ADR-022 P6: purchase orders (no stock effect)
ALTER TABLE dbo.doc_series DROP CONSTRAINT ck_doc_series_doc_type;
ALTER TABLE dbo.doc_series ADD CONSTRAINT ck_doc_series_doc_type CHECK (doc_type IN ('SALES_INVOICE', 'SALES_RETURN',
    'DELIVERY_CHALLAN', 'PURCHASE_RECEIPT', 'PURCHASE_RETURN', 'STOCK_TRANSFER', 'STOCK_ADJUSTMENT', 'STOCK_OPENING',
    'PURCHASE_ORDER'));

CREATE TABLE dbo.purchase_order (
    id             BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_purchase_order PRIMARY KEY,
    doc_no         NVARCHAR(50)   NULL,
    company_id     BIGINT         NOT NULL CONSTRAINT fk_purchase_order_company REFERENCES dbo.company (id),
    location_id    BIGINT         NOT NULL CONSTRAINT fk_purchase_order_location REFERENCES dbo.location (id),
    supplier_id    BIGINT         NOT NULL CONSTRAINT fk_purchase_order_supplier REFERENCES dbo.supplier (id),
    status         VARCHAR(20)    NOT NULL,
    order_date     DATE           NULL,
    expected_date  DATE           NULL,
    note           NVARCHAR(500)  NULL,
    ordered_at     DATETIME2(3)   NULL,
    ordered_by     NVARCHAR(100)  NULL,
    closed_at      DATETIME2(3)   NULL,
    closed_by      NVARCHAR(100)  NULL,
    version        INT            NOT NULL CONSTRAINT df_purchase_order_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT ck_purchase_order_status CHECK (status IN ('DRAFT', 'ORDERED', 'PARTIAL', 'RECEIVED', 'CLOSED', 'CANCELLED')),
    CONSTRAINT ck_purchase_order_numbered CHECK (status IN ('DRAFT', 'CANCELLED') OR (doc_no IS NOT NULL AND order_date IS NOT NULL)),
    CONSTRAINT ck_purchase_order_dates CHECK (expected_date IS NULL OR order_date IS NULL OR expected_date >= order_date)
);
CREATE UNIQUE INDEX uq_purchase_order_company_doc_no ON dbo.purchase_order (company_id, doc_no) WHERE doc_no IS NOT NULL;
CREATE INDEX ix_purchase_order_location_status ON dbo.purchase_order (location_id, status);
CREATE INDEX ix_purchase_order_company ON dbo.purchase_order (company_id);
CREATE INDEX ix_purchase_order_supplier ON dbo.purchase_order (supplier_id);

CREATE TABLE dbo.purchase_order_line (
    id                BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_purchase_order_line PRIMARY KEY,
    purchase_order_id BIGINT         NOT NULL CONSTRAINT fk_purchase_order_line_order REFERENCES dbo.purchase_order (id),
    line_no           INT            NOT NULL,
    product_id        BIGINT         NOT NULL CONSTRAINT fk_purchase_order_line_product REFERENCES dbo.product (id),
    pack_unit_id      BIGINT         NOT NULL CONSTRAINT fk_purchase_order_line_pack REFERENCES dbo.pack_unit (id),
    pack_name         NVARCHAR(40)   NOT NULL,          -- snapshot at save
    pack_size         DECIMAL(19,4)  NOT NULL,          -- base units per pack, snapshot
    vatable           BIT            NOT NULL,          -- product VAT category, snapshot
    qty               DECIMAL(19,4)  NOT NULL,          -- paid packs
    free_qty          DECIMAL(19,4)  NOT NULL CONSTRAINT df_purchase_order_line_free_qty DEFAULT 0,
    rate              DECIMAL(19,4)  NOT NULL,          -- NPR per pack
    discount_percent  DECIMAL(19,4)  NOT NULL CONSTRAINT df_purchase_order_line_discount DEFAULT 0,
    received_qty      DECIMAL(19,4)  NOT NULL CONSTRAINT df_purchase_order_line_received DEFAULT 0,   -- packs, paid + free (File 4)
    version           INT            NOT NULL CONSTRAINT df_purchase_order_line_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT uq_purchase_order_line_no UNIQUE (purchase_order_id, line_no),
    CONSTRAINT ck_purchase_order_line_qty CHECK (qty >= 0 AND free_qty >= 0 AND qty + free_qty > 0),
    CONSTRAINT ck_purchase_order_line_pack_size CHECK (pack_size > 0),
    CONSTRAINT ck_purchase_order_line_rate CHECK (rate >= 0),
    CONSTRAINT ck_purchase_order_line_discount CHECK (discount_percent BETWEEN 0 AND 100),
    CONSTRAINT ck_purchase_order_line_received CHECK (received_qty >= 0)
);
CREATE INDEX ix_purchase_order_line_product ON dbo.purchase_order_line (product_id);
CREATE INDEX ix_purchase_order_line_pack ON dbo.purchase_order_line (pack_unit_id);

DENY DELETE ON dbo.purchase_order TO pp_runtime;     -- cancel, never delete (draft lines may be replaced)

-- ---- permission (ADR-022 P8) ----
INSERT INTO dbo.permission (code, description, created_at, created_by, updated_at, updated_by)
VALUES ('procurement.order.manage', N'Create, send, cancel and close purchase orders',
        SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway');

INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM dbo.role r JOIN dbo.permission p ON p.code = 'procurement.order.manage'
WHERE r.code IN ('SYSTEM_ADMIN', 'OWNER', 'BRANCH_MANAGER');