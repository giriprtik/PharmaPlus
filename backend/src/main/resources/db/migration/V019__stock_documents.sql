CREATE TABLE dbo.stock_document (
    id             BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_stock_document PRIMARY KEY,
    doc_type       VARCHAR(20)    NOT NULL,
    doc_no         NVARCHAR(40)   NULL,
    company_id     BIGINT         NOT NULL CONSTRAINT fk_stock_document_company REFERENCES dbo.company (id),
    location_id    BIGINT         NOT NULL CONSTRAINT fk_stock_document_location REFERENCES dbo.location (id),
    status         VARCHAR(20)    NOT NULL,
    note           NVARCHAR(500)  NULL,
    submitted_at   DATETIME2(3)   NULL,
    submitted_by   NVARCHAR(100)  NULL,
    decided_at     DATETIME2(3)   NULL,
    decided_by     NVARCHAR(100)  NULL,
    reject_reason  NVARCHAR(500)  NULL,
    version        INT            NOT NULL,
    created_at     DATETIME2(3)   NOT NULL,
    created_by     NVARCHAR(100)  NOT NULL,
    updated_at     DATETIME2(3)   NOT NULL,
    updated_by     NVARCHAR(100)  NOT NULL,
    CONSTRAINT ck_stock_document_type   CHECK (doc_type IN ('OPENING', 'ADJUSTMENT')),
    CONSTRAINT ck_stock_document_status CHECK (status IN ('DRAFT', 'SUBMITTED', 'POSTED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT ck_stock_document_opening_flow CHECK (doc_type <> 'OPENING' OR status NOT IN ('SUBMITTED', 'REJECTED')),
    CONSTRAINT ck_stock_document_numbered CHECK (status NOT IN ('SUBMITTED', 'POSTED', 'REJECTED') OR doc_no IS NOT NULL),
    -- S15: an adjustment is never posted by the person who submitted it
    CONSTRAINT ck_stock_document_four_eyes CHECK (doc_type <> 'ADJUSTMENT' OR status <> 'POSTED'
        OR (submitted_by IS NOT NULL AND decided_by IS NOT NULL AND decided_by <> submitted_by)),
    CONSTRAINT ck_stock_document_rejected CHECK (status <> 'REJECTED'
        OR (decided_by IS NOT NULL AND LEN(LTRIM(reject_reason)) > 0))
);
CREATE UNIQUE INDEX uq_stock_document_company_doc_no ON dbo.stock_document (company_id, doc_no) WHERE doc_no IS NOT NULL;
CREATE INDEX ix_stock_document_location_status ON dbo.stock_document (location_id, status);

CREATE TABLE dbo.stock_document_line (
    id           BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_stock_document_line PRIMARY KEY,
    document_id  BIGINT         NOT NULL CONSTRAINT fk_stock_document_line_document REFERENCES dbo.stock_document (id),
    line_no      INT            NOT NULL,
    product_id   BIGINT         NOT NULL CONSTRAINT fk_stock_document_line_product REFERENCES dbo.product (id),
    batch_id     BIGINT         NULL     CONSTRAINT fk_stock_document_line_batch REFERENCES dbo.batch (id),
    batch_no     NVARCHAR(40)   NULL,
    mfg_date     DATE           NULL,
    expiry_date  DATE           NULL,
    direction    VARCHAR(3)     NOT NULL,
    qty          DECIMAL(19,4)  NOT NULL,
    reason       VARCHAR(20)    NULL,
    note         NVARCHAR(200)  NULL,
    version      INT            NOT NULL,
    created_at   DATETIME2(3)   NOT NULL,
    created_by   NVARCHAR(100)  NOT NULL,
    updated_at   DATETIME2(3)   NOT NULL,
    updated_by   NVARCHAR(100)  NOT NULL,
    CONSTRAINT uq_stock_document_line_no UNIQUE (document_id, line_no),
    CONSTRAINT ck_stock_document_line_direction CHECK (direction IN ('IN', 'OUT')),
    CONSTRAINT ck_stock_document_line_qty CHECK (qty > 0),
    CONSTRAINT ck_stock_document_line_reason CHECK (reason IS NULL OR reason IN
        ('DAMAGED', 'EXPIRED', 'LOST', 'THEFT', 'FOUND', 'COUNT_CORRECTION', 'OTHER')),
    CONSTRAINT ck_stock_document_line_reason_direction CHECK (reason IS NULL
        OR (reason IN ('DAMAGED', 'EXPIRED', 'LOST', 'THEFT') AND direction = 'OUT')
        OR (reason = 'FOUND' AND direction = 'IN')
        OR reason IN ('COUNT_CORRECTION', 'OTHER')),
    CONSTRAINT ck_stock_document_line_other_note CHECK (reason IS NULL OR reason <> 'OTHER' OR LEN(LTRIM(note)) > 0),
    CONSTRAINT ck_stock_document_line_dates CHECK (mfg_date IS NULL OR expiry_date IS NULL OR mfg_date <= expiry_date)
);
-- uq_stock_document_line_no starts with document_id → covers that FK (SchemaGuard)
CREATE INDEX ix_stock_document_line_product ON dbo.stock_document_line (product_id);
CREATE INDEX ix_stock_document_line_batch ON dbo.stock_document_line (batch_id);

DENY DELETE ON dbo.stock_document TO pp_runtime;   -- cancel, never delete (S14). Draft lines may be replaced.