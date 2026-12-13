-- Apply V54 migration: Add base unit conversion fields to inventory_units
-- Run this directly against your PostgreSQL database

-- Add the three new columns
ALTER TABLE inventory_units
    ADD COLUMN IF NOT EXISTS base_unit_id BIGINT,
    ADD COLUMN IF NOT EXISTS conversion_factor NUMERIC(19, 8),
    ADD COLUMN IF NOT EXISTS is_base_unit BOOLEAN NOT NULL DEFAULT FALSE;

-- Add foreign key constraint for base_unit_id (self-referential)
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.table_constraints 
        WHERE constraint_name = 'fk_inventory_units_base_unit' 
        AND table_name = 'inventory_units'
    ) THEN
        ALTER TABLE inventory_units
            ADD CONSTRAINT fk_inventory_units_base_unit
                FOREIGN KEY (base_unit_id)
                REFERENCES inventory_units (id);
    END IF;
END $$;

-- Create index for base_unit_id lookups
CREATE INDEX IF NOT EXISTS idx_inventory_units_base_unit 
    ON inventory_units (tenant_id, company_id, base_unit_id);

-- Comments for documentation
COMMENT ON COLUMN inventory_units.base_unit_id IS 'Optional reference to a base unit in the same dimension for standard conversions (e.g., G references KG)';
COMMENT ON COLUMN inventory_units.conversion_factor IS 'Conversion factor from this unit to the base unit (e.g., 1000 for G when base is KG)';
COMMENT ON COLUMN inventory_units.is_base_unit IS 'Indicates this unit is a base/reference unit for its dimension (e.g., KG for MASS)';