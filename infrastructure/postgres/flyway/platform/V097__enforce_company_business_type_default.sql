-- Enforce business_type column default and backfill existing companies (preserving RESTAURANT on AK Restaurant)
ALTER TABLE IF EXISTS companies ADD COLUMN IF NOT EXISTS business_type VARCHAR(40);
UPDATE companies SET business_type = 'RESTAURANT' WHERE business_type IS NULL OR TRIM(business_type) = '';
ALTER TABLE IF EXISTS companies ALTER COLUMN business_type SET DEFAULT 'RESTAURANT';
ALTER TABLE IF EXISTS companies ALTER COLUMN business_type SET NOT NULL;
