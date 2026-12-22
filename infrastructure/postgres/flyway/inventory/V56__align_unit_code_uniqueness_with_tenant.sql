-- Migration: V56
-- Description: Scope the unit code unique constraint by tenant as well as company,
-- so the database-level uniqueness matches the application scoping
-- (tenant_id, company_id, code) used by every UnitRepository finder.
--
-- company_id is already globally unique, so no existing rows violate the
-- widened constraint; this is purely a defense-in-depth alignment.

ALTER TABLE inventory_units
    DROP CONSTRAINT IF EXISTS uk_company_unit_code;

ALTER TABLE inventory_units
    ADD CONSTRAINT uk_company_unit_code UNIQUE (tenant_id, company_id, code);
