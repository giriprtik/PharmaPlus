-- ADR-025: stock transfers (in branch / between branches), discrepancies, requisitions.

-- 1. A series for requisitions (latest list: V022).
ALTER TABLE dbo.doc_series DROP CONSTRAINT ck_doc_series_doc_type;
ALTER TABLE dbo.doc_series ADD CONSTRAINT ck_doc_series_doc_type CHECK (doc_type IN ('SALES_INVOICE', 'SALES_RETURN',
    'DELIVERY_CHALLAN', 'PURCHASE_RECEIPT', 'PURCHASE_RETURN', 'STOCK_TRANSFER', 'STOCK_ADJUSTMENT', 'STOCK_OPENING',
    'PURCHASE_ORDER', 'STOCK_REQUISITION'));

-- 2. Requisitions (T5).
CREATE TABLE dbo.stock_requisition (
    id                       BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_stock_requisition PRIMARY KEY,
    doc_no                   NVARCHAR(40)   NOT NULL,
    company_id               BIGINT         NOT NULL,
    requesting_location_id   BIGINT         NOT NULL CONSTRAINT fk_stock_requisition_requesting REFERENCES dbo.location (id),
    supplying_location_id    BIGINT         NOT NULL CONSTRAINT fk_stock_requisition_supplying REFERENCES dbo.location (id),
    status                   VARCHAR(20)    NOT NULL,
    note                     NVARCHAR(200)  NULL,
    version                  INT            NOT NULL CONSTRAINT df_stock_requisition_version DEFAULT 0,
    created_at               DATETIME2(3)   NOT NULL,
    created_by               NVARCHAR(100)  NOT NULL,
    updated_at               DATETIME2(3)   NOT NULL,
    updated_by               NVARCHAR(100)  NOT NULL,
    CONSTRAINT uq_stock_requisition_doc_no UNIQUE (company_id, doc_no),
    CONSTRAINT ck_stock_requisition_status CHECK (status IN ('OPEN', 'PARTIAL', 'FILLED', 'CANCELLED')),
    CONSTRAINT ck_stock_requisition_places CHECK (requesting_location_id <> supplying_location_id)
);
CREATE INDEX ix_stock_requisition_requesting ON dbo.stock_requisition (requesting_location_id, status);
CREATE INDEX ix_stock_requisition_supplying ON dbo.stock_requisition (supplying_location_id, status);

CREATE TABLE dbo.stock_requisition_line (
    id                    BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_stock_requisition_line PRIMARY KEY,
    stock_requisition_id  BIGINT         NOT NULL CONSTRAINT fk_stock_requisition_line_req REFERENCES dbo.stock_requisition (id),
    line_no               INT            NOT NULL,
    product_id            BIGINT         NOT NULL CONSTRAINT fk_stock_requisition_line_product REFERENCES dbo.product (id),
    pack_unit_id          BIGINT         NOT NULL CONSTRAINT fk_stock_requisition_line_pack REFERENCES dbo.pack_unit (id),
    qty                   DECIMAL(19,4)  NOT NULL,     -- in packs
    base_qty              DECIMAL(19,4)  NOT NULL,
    version               INT            NOT NULL CONSTRAINT df_stock_requisition_line_version DEFAULT 0,
    created_at            DATETIME2(3)   NOT NULL,
    created_by            NVARCHAR(100)  NOT NULL,
    updated_at            DATETIME2(3)   NOT NULL,
    updated_by            NVARCHAR(100)  NOT NULL,
    CONSTRAINT uq_stock_requisition_line UNIQUE (stock_requisition_id, line_no),
    CONSTRAINT ck_stock_requisition_line_qty CHECK (qty > 0 AND base_qty > 0)
);
CREATE INDEX ix_stock_requisition_line_product ON dbo.stock_requisition_line (product_id);
CREATE INDEX ix_stock_requisition_line_pack ON dbo.stock_requisition_line (pack_unit_id);

-- 3. Transfers (T1–T3).
CREATE TABLE dbo.stock_transfer (
    id                    BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_stock_transfer PRIMARY KEY,
    doc_no                NVARCHAR(40)   NULL,                 -- at posting (in branch) / dispatch (between)
    company_id            BIGINT         NOT NULL,
    kind                  VARCHAR(20)    NOT NULL,
    status                VARCHAR(20)    NOT NULL,
    from_location_id      BIGINT         NOT NULL CONSTRAINT fk_stock_transfer_from REFERENCES dbo.location (id),
    to_location_id        BIGINT         NOT NULL CONSTRAINT fk_stock_transfer_to REFERENCES dbo.location (id),
    transit_location_id   BIGINT         NULL     CONSTRAINT fk_stock_transfer_transit REFERENCES dbo.location (id),
    stock_requisition_id  BIGINT         NULL     CONSTRAINT fk_stock_transfer_requisition REFERENCES dbo.stock_requisition (id),
    note                  NVARCHAR(200)  NULL,
    dispatched_by         NVARCHAR(100)  NULL,
    dispatched_at         DATETIME2(3)   NULL,
    received_by           NVARCHAR(100)  NULL,
    received_at           DATETIME2(3)   NULL,
    version               INT            NOT NULL CONSTRAINT df_stock_transfer_version DEFAULT 0,
    created_at            DATETIME2(3)   NOT NULL,
    created_by            NVARCHAR(100)  NOT NULL,
    updated_at            DATETIME2(3)   NOT NULL,
    updated_by            NVARCHAR(100)  NOT NULL,
    CONSTRAINT ck_stock_transfer_kind CHECK (kind IN ('IN_BRANCH', 'BETWEEN_BRANCHES')),
    CONSTRAINT ck_stock_transfer_status CHECK (status IN ('DRAFT', 'POSTED', 'DISPATCHED', 'RECEIVED', 'CANCELLED')),
    CONSTRAINT ck_stock_transfer_kind_status CHECK (
        (kind = 'IN_BRANCH' AND status IN ('DRAFT', 'POSTED', 'CANCELLED'))
        OR (kind = 'BETWEEN_BRANCHES' AND status IN ('DRAFT', 'DISPATCHED', 'RECEIVED', 'CANCELLED'))),
    CONSTRAINT ck_stock_transfer_places CHECK (from_location_id <> to_location_id),
    CONSTRAINT ck_stock_transfer_numbered CHECK (status IN ('DRAFT', 'CANCELLED') OR doc_no IS NOT NULL),
    CONSTRAINT ck_stock_transfer_dispatched CHECK (status NOT IN ('DISPATCHED', 'RECEIVED')
        OR (transit_location_id IS NOT NULL AND dispatched_by IS NOT NULL AND dispatched_at IS NOT NULL)),
    CONSTRAINT ck_stock_transfer_received CHECK (status <> 'RECEIVED' OR (received_by IS NOT NULL AND received_at IS NOT NULL))
);
CREATE UNIQUE INDEX uq_stock_transfer_doc_no ON dbo.stock_transfer (company_id, doc_no) WHERE doc_no IS NOT NULL;
CREATE INDEX ix_stock_transfer_from ON dbo.stock_transfer (from_location_id, status);
CREATE INDEX ix_stock_transfer_to ON dbo.stock_transfer (to_location_id, status);
CREATE INDEX ix_stock_transfer_transit ON dbo.stock_transfer (transit_location_id);
CREATE INDEX ix_stock_transfer_requisition ON dbo.stock_transfer (stock_requisition_id);

CREATE TABLE dbo.stock_transfer_line (
    id                         BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_stock_transfer_line PRIMARY KEY,
    stock_transfer_id          BIGINT         NOT NULL CONSTRAINT fk_stock_transfer_line_transfer REFERENCES dbo.stock_transfer (id),
    line_no                    INT            NOT NULL,
    product_id                 BIGINT         NOT NULL CONSTRAINT fk_stock_transfer_line_product REFERENCES dbo.product (id),
    batch_id                   BIGINT         NOT NULL CONSTRAINT fk_stock_transfer_line_batch REFERENCES dbo.batch (id),
    stock_requisition_line_id  BIGINT         NULL     CONSTRAINT fk_stock_transfer_line_req_line REFERENCES dbo.stock_requisition_line (id),
    qty                        DECIMAL(19,4)  NOT NULL,     -- base units sent
    received_qty               DECIMAL(19,4)  NULL,         -- base units that arrived (between branches)
    version                    INT            NOT NULL CONSTRAINT df_stock_transfer_line_version DEFAULT 0,
    created_at                 DATETIME2(3)   NOT NULL,
    created_by                 NVARCHAR(100)  NOT NULL,
    updated_at                 DATETIME2(3)   NOT NULL,
    updated_by                 NVARCHAR(100)  NOT NULL,
    CONSTRAINT uq_stock_transfer_line UNIQUE (stock_transfer_id, line_no),
    CONSTRAINT ck_stock_transfer_line_qty CHECK (qty > 0 AND (received_qty IS NULL OR received_qty >= 0))
);
CREATE INDEX ix_stock_transfer_line_product ON dbo.stock_transfer_line (product_id);
CREATE INDEX ix_stock_transfer_line_batch ON dbo.stock_transfer_line (batch_id);
CREATE INDEX ix_stock_transfer_line_req_line ON dbo.stock_transfer_line (stock_requisition_line_id);

-- 4. Discrepancies found on receipt (T3/T4): one person proposes, another confirms.
CREATE TABLE dbo.transfer_discrepancy (
    id                      BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_transfer_discrepancy PRIMARY KEY,
    stock_transfer_line_id  BIGINT         NOT NULL CONSTRAINT fk_transfer_discrepancy_line REFERENCES dbo.stock_transfer_line (id),
    kind                    VARCHAR(10)    NOT NULL,
    qty                     DECIMAL(19,4)  NOT NULL,       -- base units
    status                  VARCHAR(20)    NOT NULL,
    proposed_resolution     VARCHAR(20)    NULL,
    proposed_by             NVARCHAR(100)  NULL,
    proposed_at             DATETIME2(3)   NULL,
    confirmed_by            NVARCHAR(100)  NULL,
    confirmed_at            DATETIME2(3)   NULL,
    note                    NVARCHAR(200)  NULL,
    version                 INT            NOT NULL CONSTRAINT df_transfer_discrepancy_version DEFAULT 0,
    created_at              DATETIME2(3)   NOT NULL,
    created_by              NVARCHAR(100)  NOT NULL,
    updated_at              DATETIME2(3)   NOT NULL,
    updated_by              NVARCHAR(100)  NOT NULL,
    CONSTRAINT uq_transfer_discrepancy_line UNIQUE (stock_transfer_line_id),          -- one per line; also the FK index
    CONSTRAINT ck_transfer_discrepancy_kind CHECK (kind IN ('SHORT', 'EXCESS')),
    CONSTRAINT ck_transfer_discrepancy_qty CHECK (qty > 0),
    CONSTRAINT ck_transfer_discrepancy_status CHECK (status IN ('OPEN', 'PROPOSED', 'RESOLVED')),
    CONSTRAINT ck_transfer_discrepancy_resolution CHECK (proposed_resolution IS NULL OR proposed_resolution IN
        ('FOUND', 'WRITTEN_OFF', 'ACCEPTED', 'REJECTED')),
    CONSTRAINT ck_transfer_discrepancy_fits CHECK (proposed_resolution IS NULL
        OR (kind = 'SHORT' AND proposed_resolution IN ('FOUND', 'WRITTEN_OFF'))
        OR (kind = 'EXCESS' AND proposed_resolution IN ('ACCEPTED', 'REJECTED'))),
    CONSTRAINT ck_transfer_discrepancy_two_people CHECK (confirmed_by IS NULL OR confirmed_by <> proposed_by)
);
CREATE INDEX ix_transfer_discrepancy_status ON dbo.transfer_discrepancy (status);

-- 5. Rights (T6).
INSERT INTO dbo.permission (code, description, created_at, created_by, updated_at, updated_by)
VALUES ('inventory.transfer', N'Move stock: transfers within a branch, dispatch to and receive from other branches',
        SYSUTCDATETIME(), N'flyway', SYSUTCDATETIME(), N'flyway'),
       ('inventory.requisition', N'Request stock from another location or branch',
        SYSUTCDATETIME(), N'flyway', SYSUTCDATETIME(), N'flyway');

INSERT INTO dbo.role_permission (role_id, permission_id)
SELECT r.id, p.id FROM dbo.role r JOIN dbo.permission p ON p.code IN ('inventory.transfer', 'inventory.requisition')
WHERE r.code IN ('SYSTEM_ADMIN', 'OWNER', 'BRANCH_MANAGER', 'STAFF');