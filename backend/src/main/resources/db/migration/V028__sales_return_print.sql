-- ADR-024 R5: credit-note prints, counted like invoice prints (ADR-023 S11).
CREATE TABLE dbo.sales_return_print (
    id               BIGINT IDENTITY(1,1) NOT NULL CONSTRAINT pk_sales_return_print PRIMARY KEY,
    sales_return_id  BIGINT        NOT NULL CONSTRAINT fk_sales_return_print_return REFERENCES dbo.sales_return (id),
    copy_no          INT           NOT NULL CONSTRAINT ck_sales_return_print_copy_no CHECK (copy_no >= 1),
    created_at       DATETIME2(3)  NOT NULL,
    created_by       NVARCHAR(100) NOT NULL,
    CONSTRAINT uq_sales_return_print UNIQUE (sales_return_id, copy_no)
);

DENY UPDATE, DELETE ON dbo.sales_return_print TO pp_runtime;