-- ADR-024 R9–R11: stock back to the supplier against a posted goods receipt. Draft → post by a second person.
CREATE TABLE dbo.supplier_return (
    id                BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_supplier_return PRIMARY KEY,
    doc_no            NVARCHAR(40)   NULL,                       -- set when posted
    company_id        BIGINT         NOT NULL,
    branch_id         BIGINT         NOT NULL,
    location_id       BIGINT         NOT NULL CONSTRAINT fk_supplier_return_location REFERENCES dbo.location (id),
    goods_receipt_id  BIGINT         NOT NULL CONSTRAINT fk_supplier_return_receipt REFERENCES dbo.goods_receipt (id),
    supplier_id       BIGINT         NOT NULL CONSTRAINT fk_supplier_return_supplier REFERENCES dbo.supplier (id),
    status            VARCHAR(20)    NOT NULL,
    reason            NVARCHAR(200)  NOT NULL,
    return_date       DATE           NULL,
    total_amount      DECIMAL(19,4)  NULL,
    posted_by         NVARCHAR(100)  NULL,
    posted_at         DATETIME2(3)   NULL,
    version           INT            NOT NULL CONSTRAINT df_supplier_return_version DEFAULT 0,
    created_at        DATETIME2(3)   NOT NULL,
    created_by        NVARCHAR(100)  NOT NULL,
    updated_at        DATETIME2(3)   NOT NULL,
    updated_by        NVARCHAR(100)  NOT NULL,
    CONSTRAINT ck_supplier_return_status CHECK (status IN ('DRAFT', 'POSTED', 'CANCELLED')),
    CONSTRAINT ck_supplier_return_posted CHECK (status <> 'POSTED'
        OR (doc_no IS NOT NULL AND return_date IS NOT NULL AND posted_by IS NOT NULL AND posted_at IS NOT NULL))
);
CREATE UNIQUE INDEX uq_supplier_return_doc_no ON dbo.supplier_return (company_id, doc_no) WHERE doc_no IS NOT NULL;
CREATE INDEX ix_supplier_return_location_status ON dbo.supplier_return (location_id, status);
CREATE INDEX ix_supplier_return_receipt ON dbo.supplier_return (goods_receipt_id);
CREATE INDEX ix_supplier_return_supplier ON dbo.supplier_return (supplier_id);

CREATE TABLE dbo.supplier_return_line (
    id                     BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_supplier_return_line PRIMARY KEY,
    supplier_return_id     BIGINT         NOT NULL CONSTRAINT fk_supplier_return_line_return REFERENCES dbo.supplier_return (id),
    line_no                INT            NOT NULL,
    goods_receipt_line_id  BIGINT         NOT NULL CONSTRAINT fk_supplier_return_line_receipt_line REFERENCES dbo.goods_receipt_line (id),
    batch_id               BIGINT         NOT NULL CONSTRAINT fk_supplier_return_line_batch REFERENCES dbo.batch (id),
    from_location_id       BIGINT         NOT NULL CONSTRAINT fk_supplier_return_line_from REFERENCES dbo.location (id),
    qty                    DECIMAL(19,4)  NOT NULL,     -- in the receipt line's pack
    base_qty               DECIMAL(19,4)  NOT NULL,
    unit_cost              DECIMAL(19,4)  NULL,         -- per base unit, without VAT (from the receipt line)
    amount                 DECIMAL(19,4)  NULL,
    version                INT            NOT NULL CONSTRAINT df_supplier_return_line_version DEFAULT 0,
    created_at             DATETIME2(3)   NOT NULL,
    created_by             NVARCHAR(100)  NOT NULL,
    updated_at             DATETIME2(3)   NOT NULL,
    updated_by             NVARCHAR(100)  NOT NULL,
    CONSTRAINT uq_supplier_return_line UNIQUE (supplier_return_id, line_no),
    CONSTRAINT ck_supplier_return_line_qty CHECK (qty > 0 AND base_qty > 0)
);
CREATE INDEX ix_supplier_return_line_receipt_line ON dbo.supplier_return_line (goods_receipt_line_id);
CREATE INDEX ix_supplier_return_line_batch ON dbo.supplier_return_line (batch_id);
CREATE INDEX ix_supplier_return_line_from ON dbo.supplier_return_line (from_location_id);

INSERT INTO dbo.permission (code, description, created_at, created_by, updated_at, updated_by)
VALUES ('procurement.return', N'Draft and post returns to suppliers (stock out)', SYSUTCDATETIME(), N'flyway', SYSUTCDATETIME(), N'flyway');

INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM dbo.role r JOIN dbo.permission p ON p.code = 'procurement.return'
WHERE r.code IN ('SYSTEM_ADMIN', 'OWNER', 'BRANCH_MANAGER', 'STAFF');