-- ADR-023 S9: invoices never change, so prints are counted in their own insert-only table.
-- copy_no 1 is the original; every later print is a marked copy.
CREATE TABLE dbo.sales_invoice_print (
    id                BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_sales_invoice_print PRIMARY KEY,
    sales_invoice_id  BIGINT        NOT NULL CONSTRAINT fk_sales_invoice_print_invoice REFERENCES dbo.sales_invoice (id),
    copy_no           INT           NOT NULL CONSTRAINT ck_sales_invoice_print_copy_no CHECK (copy_no >= 1),
    created_at        DATETIME2(3)  NOT NULL,
    created_by        NVARCHAR(100) NOT NULL,
    version           INT           NOT NULL CONSTRAINT df_sales_invoice_print_version DEFAULT 0,
    updated_at        DATETIME2(3)  NOT NULL,
    updated_by        NVARCHAR(100) NOT NULL,
    CONSTRAINT uq_sales_invoice_print UNIQUE (sales_invoice_id, copy_no)     -- also the FK's index
);

DENY UPDATE, DELETE ON dbo.sales_invoice_print TO pp_app;

-- an issued invoice is final
DENY UPDATE, DELETE ON dbo.sales_invoice TO pp_runtime;
DENY UPDATE, DELETE ON dbo.sales_invoice_line TO pp_runtime;
DENY UPDATE, DELETE ON dbo.sales_payment TO pp_runtime;