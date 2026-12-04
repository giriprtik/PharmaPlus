-- V016: database backstops for catalogue names (ADR-020 C17). The services check first and return 409 DUPLICATE_NAME;
-- these catch two admins saving at once. Case-insensitive through the database collation, like uq_generic_name.
ALTER TABLE dbo.unit_of_measure  ADD CONSTRAINT uq_unit_of_measure_name         UNIQUE (name);
ALTER TABLE dbo.manufacturer     ADD CONSTRAINT uq_manufacturer_name            UNIQUE (name);
-- Siblings only. SQL Server treats NULLs as equal in a UNIQUE constraint, so this also covers top-level categories.
ALTER TABLE dbo.product_category ADD CONSTRAINT uq_product_category_parent_name UNIQUE (parent_id, name);