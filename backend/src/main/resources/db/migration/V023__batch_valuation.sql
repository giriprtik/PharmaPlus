-- ADR-022 P5: batch cost and MRP (per base unit), cost snapshot on every ledger row. NULL = not known (opening stock, F85).
ALTER TABLE dbo.batch ADD
    unit_cost DECIMAL(19,4) NULL CONSTRAINT ck_batch_unit_cost CHECK (unit_cost IS NULL OR unit_cost >= 0),
    mrp       DECIMAL(19,4) NULL CONSTRAINT ck_batch_mrp CHECK (mrp IS NULL OR mrp >= 0);

ALTER TABLE dbo.stock_ledger ADD
    unit_cost DECIMAL(19,4) NULL CONSTRAINT ck_stock_ledger_unit_cost CHECK (unit_cost IS NULL OR unit_cost >= 0);
