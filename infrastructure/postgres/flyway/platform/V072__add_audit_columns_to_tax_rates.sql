-- V072: Add missing audit columns to tax_rates table
-- TaxRate entity extends TenantScopedEntity, which inherits AuditableEntity requiring created_by and updated_by.
-- Note: tax_rates is created by inventory Flyway migrations, which run after platform migrations on fresh DBs.
-- IF EXISTS ensures platform migrations do not fail on clean setups.

ALTER TABLE IF EXISTS tax_rates
    ADD COLUMN IF NOT EXISTS created_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS updated_by VARCHAR(100);
