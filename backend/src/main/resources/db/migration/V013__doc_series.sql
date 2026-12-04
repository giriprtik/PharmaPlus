-- V013: document numbering (ADR-019). A series = company (+ optional branch) + document type + pattern.
-- A counter per series and BS fiscal year hands out numbers inside the posting transaction: gap-free by rollback.
CREATE TABLE dbo.doc_series (
    id          BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_doc_series PRIMARY KEY,
    company_id  BIGINT        NOT NULL CONSTRAINT fk_doc_series_company REFERENCES dbo.company (id),
    branch_id   BIGINT        NULL     CONSTRAINT fk_doc_series_branch  REFERENCES dbo.branch (id),
    doc_type    VARCHAR(30)   NOT NULL,
    pattern     VARCHAR(40)   NOT NULL,
    seq_width   TINYINT       NOT NULL,
    version     INT           NOT NULL CONSTRAINT df_doc_series_version DEFAULT 0,
    created_at  DATETIME2(3)  NOT NULL,
    created_by  NVARCHAR(100) NOT NULL,
    updated_at  DATETIME2(3)  NOT NULL,
    updated_by  NVARCHAR(100) NOT NULL,
    -- one series per company (branch NULL = company-wide; SQL Server allows one NULL per combination) and type
    CONSTRAINT uq_doc_series_scope UNIQUE (company_id, branch_id, doc_type),
    CONSTRAINT ck_doc_series_doc_type CHECK (doc_type IN ('SALES_INVOICE', 'SALES_RETURN', 'DELIVERY_CHALLAN',
        'PURCHASE_RECEIPT', 'PURCHASE_RETURN', 'STOCK_TRANSFER', 'STOCK_ADJUSTMENT')),
    CONSTRAINT ck_doc_series_seq_width CHECK (seq_width BETWEEN 1 AND 10),
    CONSTRAINT ck_doc_series_pattern CHECK (pattern COLLATE Latin1_General_100_BIN2 LIKE '%{SEQ}%')
);
CREATE INDEX ix_doc_series_branch ON dbo.doc_series (branch_id);

CREATE TABLE dbo.doc_series_counter (
    id          BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_doc_series_counter PRIMARY KEY,
    series_id   BIGINT        NOT NULL CONSTRAINT fk_doc_series_counter_doc_series REFERENCES dbo.doc_series (id),
    fiscal_year SMALLINT      NOT NULL,          -- BS start year: 2082 = FY 2082/83
    next_no     BIGINT        NOT NULL CONSTRAINT df_doc_series_counter_next_no DEFAULT 1,
    version     INT           NOT NULL CONSTRAINT df_doc_series_counter_version DEFAULT 0,
    created_at  DATETIME2(3)  NOT NULL,
    created_by  NVARCHAR(100) NOT NULL,
    updated_at  DATETIME2(3)  NOT NULL,
    updated_by  NVARCHAR(100) NOT NULL,
    CONSTRAINT uq_doc_series_counter UNIQUE (series_id, fiscal_year),
    CONSTRAINT ck_doc_series_counter_next_no CHECK (next_no >= 1),
    CONSTRAINT ck_doc_series_counter_fiscal_year CHECK (fiscal_year BETWEEN 2000 AND 2200)
);

-- Deleting a series or counter would restart numbering: never allowed to the application.
DENY DELETE ON dbo.doc_series TO pp_runtime;
DENY DELETE ON dbo.doc_series_counter TO pp_runtime;