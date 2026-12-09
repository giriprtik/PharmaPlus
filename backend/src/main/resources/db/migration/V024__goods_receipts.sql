-- ADR-022 P7: goods receipts. Every decimal DECIMAL(19,4) (standards §1); amounts rounded to the paisa by PurchaseLineMath.
CREATE TABLE dbo.goods_receipt (
    id                    BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_goods_receipt PRIMARY KEY,
    doc_no                NVARCHAR(50)   NULL,
    company_id            BIGINT         NOT NULL CONSTRAINT fk_goods_receipt_company REFERENCES dbo.company (id),
    location_id           BIGINT         NOT NULL CONSTRAINT fk_goods_receipt_location REFERENCES dbo.location (id),
    supplier_id           BIGINT         NOT NULL CONSTRAINT fk_goods_receipt_supplier REFERENCES dbo.supplier (id),
    purchase_order_id     BIGINT         NULL     CONSTRAINT fk_goods_receipt_order REFERENCES dbo.purchase_order (id),
    supplier_invoice_no   NVARCHAR(50)   NOT NULL,          -- normalised: trimmed, upper-case, single spaces
    supplier_invoice_date DATE           NOT NULL,
    received_date         DATE           NULL,              -- set when posted
    status                VARCHAR(20)    NOT NULL,
    vat_rate              DECIMAL(19,4)  NULL,              -- the rate used when posted
    gross_amount          DECIMAL(19,4)  NULL,
    discount_amount       DECIMAL(19,4)  NULL,
    net_amount            DECIMAL(19,4)  NULL,
    vat_amount            DECIMAL(19,4)  NULL,
    total_amount          DECIMAL(19,4)  NULL,
    note                  NVARCHAR(500)  NULL,
    posted_at             DATETIME2(3)   NULL,
    posted_by             NVARCHAR(100)  NULL,
    cancelled_at          DATETIME2(3)   NULL,
    cancelled_by          NVARCHAR(100)  NULL,
    version               INT            NOT NULL CONSTRAINT df_goods_receipt_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT ck_goods_receipt_status CHECK (status IN ('DRAFT', 'POSTED', 'CANCELLED')),
    CONSTRAINT ck_goods_receipt_posted CHECK (status <> 'POSTED' OR (doc_no IS NOT NULL AND received_date IS NOT NULL
        AND vat_rate IS NOT NULL AND total_amount IS NOT NULL AND posted_by IS NOT NULL))
);
-- The same supplier bill can't be entered twice (cancelled drafts don't count). Q-PRO 4 may relax this.
CREATE UNIQUE INDEX uq_goods_receipt_supplier_invoice ON dbo.goods_receipt (supplier_id, supplier_invoice_no)
    WHERE status <> 'CANCELLED';
CREATE UNIQUE INDEX uq_goods_receipt_company_doc_no ON dbo.goods_receipt (company_id, doc_no) WHERE doc_no IS NOT NULL;
CREATE INDEX ix_goods_receipt_location_status ON dbo.goods_receipt (location_id, status);
CREATE INDEX ix_goods_receipt_company ON dbo.goods_receipt (company_id);
CREATE INDEX ix_goods_receipt_supplier ON dbo.goods_receipt (supplier_id);
CREATE INDEX ix_goods_receipt_order ON dbo.goods_receipt (purchase_order_id);

CREATE TABLE dbo.goods_receipt_line (
    id                     BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_goods_receipt_line PRIMARY KEY,
    goods_receipt_id       BIGINT         NOT NULL CONSTRAINT fk_goods_receipt_line_receipt REFERENCES dbo.goods_receipt (id),
    line_no                INT            NOT NULL,
    purchase_order_line_id BIGINT         NULL     CONSTRAINT fk_goods_receipt_line_order_line REFERENCES dbo.purchase_order_line (id),
    product_id             BIGINT         NOT NULL CONSTRAINT fk_goods_receipt_line_product REFERENCES dbo.product (id),
    pack_unit_id           BIGINT         NOT NULL CONSTRAINT fk_goods_receipt_line_pack REFERENCES dbo.pack_unit (id),
    pack_name              NVARCHAR(40)   NOT NULL,
    pack_size              DECIMAL(19,4)  NOT NULL,
    vatable                BIT            NOT NULL,
    batch_no               VARCHAR(30)    NULL,             -- blank: automatic for non-medicines (inventory decides)
    mfg_date               DATE           NULL,
    expiry_date            DATE           NULL,
    mrp                    DECIMAL(19,4)  NULL,             -- per PACK as printed; stored per base unit on the batch
    qty                    DECIMAL(19,4)  NOT NULL,
    free_qty               DECIMAL(19,4)  NOT NULL CONSTRAINT df_goods_receipt_line_free_qty DEFAULT 0,
    rate                   DECIMAL(19,4)  NOT NULL,
    discount_percent       DECIMAL(19,4)  NOT NULL CONSTRAINT df_goods_receipt_line_discount DEFAULT 0,
    -- set when posted
    received_base_qty      DECIMAL(19,4)  NULL,
    unit_cost              DECIMAL(19,4)  NULL,             -- per base unit, without VAT
    gross_amount           DECIMAL(19,4)  NULL,
    discount_amount        DECIMAL(19,4)  NULL,
    net_amount             DECIMAL(19,4)  NULL,
    vat_amount             DECIMAL(19,4)  NULL,
    total_amount           DECIMAL(19,4)  NULL,
    batch_id               BIGINT         NULL     CONSTRAINT fk_goods_receipt_line_batch REFERENCES dbo.batch (id),
    version                INT            NOT NULL CONSTRAINT df_goods_receipt_line_version DEFAULT 0,
    created_at DATETIME2(3) NOT NULL, created_by NVARCHAR(100) NOT NULL,
    updated_at DATETIME2(3) NOT NULL, updated_by NVARCHAR(100) NOT NULL,
    CONSTRAINT uq_goods_receipt_line_no UNIQUE (goods_receipt_id, line_no),
    CONSTRAINT ck_goods_receipt_line_qty CHECK (qty >= 0 AND free_qty >= 0 AND qty + free_qty > 0),
    CONSTRAINT ck_goods_receipt_line_pack_size CHECK (pack_size > 0),
    CONSTRAINT ck_goods_receipt_line_rate CHECK (rate >= 0),
    CONSTRAINT ck_goods_receipt_line_discount CHECK (discount_percent BETWEEN 0 AND 100),
    CONSTRAINT ck_goods_receipt_line_mrp CHECK (mrp IS NULL OR mrp >= 0)
);
CREATE INDEX ix_goods_receipt_line_order_line ON dbo.goods_receipt_line (purchase_order_line_id);
CREATE INDEX ix_goods_receipt_line_product ON dbo.goods_receipt_line (product_id);
CREATE INDEX ix_goods_receipt_line_pack ON dbo.goods_receipt_line (pack_unit_id);
CREATE INDEX ix_goods_receipt_line_batch ON dbo.goods_receipt_line (batch_id);

DENY DELETE ON dbo.goods_receipt TO pp_runtime;

-- ---- permission (ADR-022 P8) ----
INSERT INTO dbo.permission (code, description, created_at, created_by, updated_at, updated_by)
VALUES ('procurement.receive', N'Enter and post goods receipts (stock in, with cost)',
        SYSUTCDATETIME(), 'flyway', SYSUTCDATETIME(), 'flyway');

INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM dbo.role r JOIN dbo.permission p ON p.code = 'procurement.receive'
WHERE r.code IN ('SYSTEM_ADMIN', 'OWNER', 'BRANCH_MANAGER', 'STAFF');