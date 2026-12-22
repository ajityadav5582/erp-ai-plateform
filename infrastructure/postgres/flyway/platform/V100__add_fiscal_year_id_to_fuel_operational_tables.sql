ALTER TABLE IF EXISTS fuel_meter_shifts
    ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;

ALTER TABLE IF EXISTS fuel_credit_slips
    ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;

ALTER TABLE IF EXISTS fuel_tank_dips
    ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;

UPDATE fuel_meter_shifts s
SET fiscal_year_id = COALESCE(
    (
        SELECT cfy.id
        FROM company_fiscal_years cfy
        WHERE cfy.tenant_id = s.tenant_id
          AND cfy.company_id = s.company_id
          AND cfy.start_date_ad IS NOT NULL
          AND cfy.end_date_ad IS NOT NULL
          AND s.shift_date BETWEEN cfy.start_date_ad AND cfy.end_date_ad
        ORDER BY cfy.is_active DESC, cfy.id DESC
        LIMIT 1
    ),
    (
        SELECT cfy.id
        FROM company_fiscal_years cfy
        WHERE cfy.tenant_id = s.tenant_id
          AND cfy.company_id = s.company_id
        ORDER BY cfy.is_active DESC, cfy.id DESC
        LIMIT 1
    )
)
WHERE s.fiscal_year_id IS NULL;

UPDATE fuel_credit_slips cs
SET fiscal_year_id = COALESCE(
    (
        SELECT s.fiscal_year_id
        FROM fuel_meter_shifts s
        WHERE s.id = cs.shift_id
    ),
    (
        SELECT cfy.id
        FROM company_fiscal_years cfy
        WHERE cfy.tenant_id = cs.tenant_id
          AND cfy.company_id = cs.company_id
        ORDER BY cfy.is_active DESC, cfy.id DESC
        LIMIT 1
    )
)
WHERE cs.fiscal_year_id IS NULL;

UPDATE fuel_tank_dips d
SET fiscal_year_id = COALESCE(
    (
        SELECT cfy.id
        FROM company_fiscal_years cfy
        WHERE cfy.tenant_id = d.tenant_id
          AND cfy.company_id = d.company_id
          AND cfy.start_date_ad IS NOT NULL
          AND cfy.end_date_ad IS NOT NULL
          AND d.dip_date BETWEEN cfy.start_date_ad AND cfy.end_date_ad
        ORDER BY cfy.is_active DESC, cfy.id DESC
        LIMIT 1
    ),
    (
        SELECT cfy.id
        FROM company_fiscal_years cfy
        WHERE cfy.tenant_id = d.tenant_id
          AND cfy.company_id = d.company_id
        ORDER BY cfy.is_active DESC, cfy.id DESC
        LIMIT 1
    )
)
WHERE d.fiscal_year_id IS NULL;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_name = 'fuel_meter_shifts')
       AND NOT EXISTS (SELECT 1 FROM fuel_meter_shifts WHERE fiscal_year_id IS NULL) THEN
        ALTER TABLE fuel_meter_shifts ALTER COLUMN fiscal_year_id SET NOT NULL;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_name = 'fuel_credit_slips')
       AND NOT EXISTS (SELECT 1 FROM fuel_credit_slips WHERE fiscal_year_id IS NULL) THEN
        ALTER TABLE fuel_credit_slips ALTER COLUMN fiscal_year_id SET NOT NULL;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_name = 'fuel_tank_dips')
       AND NOT EXISTS (SELECT 1 FROM fuel_tank_dips WHERE fiscal_year_id IS NULL) THEN
        ALTER TABLE fuel_tank_dips ALTER COLUMN fiscal_year_id SET NOT NULL;
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_fuel_meter_shifts_fy
    ON fuel_meter_shifts (tenant_id, company_id, fiscal_year_id, branch_id, shift_date);

CREATE INDEX IF NOT EXISTS idx_fuel_credit_slips_fy
    ON fuel_credit_slips (tenant_id, company_id, fiscal_year_id, branch_id, shift_id);

CREATE INDEX IF NOT EXISTS idx_fuel_tank_dips_fy
    ON fuel_tank_dips (tenant_id, company_id, fiscal_year_id, branch_id, dip_date);
