-- Opening stock documents get their own series (ADR-021 S17)
ALTER TABLE dbo.doc_series DROP CONSTRAINT ck_doc_series_doc_type;
ALTER TABLE dbo.doc_series ADD CONSTRAINT ck_doc_series_doc_type CHECK (doc_type IN ('SALES_INVOICE', 'SALES_RETURN',
    'DELIVERY_CHALLAN', 'PURCHASE_RECEIPT', 'PURCHASE_RETURN', 'STOCK_TRANSFER', 'STOCK_ADJUSTMENT', 'STOCK_OPENING'));