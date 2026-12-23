-- V104__add_paper_size_to_company_invoice_settings.sql
-- Add per-channel paper size defaults and auto-print POS toggle to company_invoice_settings.

ALTER TABLE company_invoice_settings
    ADD COLUMN IF NOT EXISTS default_paper_size VARCHAR(16) NOT NULL DEFAULT 'A4',
    ADD COLUMN IF NOT EXISTS sales_paper_size VARCHAR(16) NOT NULL DEFAULT 'A4',
    ADD COLUMN IF NOT EXISTS pos_paper_size VARCHAR(16) NOT NULL DEFAULT 'THERMAL_80MM',
    ADD COLUMN IF NOT EXISTS fuel_paper_size VARCHAR(16) NOT NULL DEFAULT 'THERMAL_80MM',
    ADD COLUMN IF NOT EXISTS auto_print_pos BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE company_invoice_settings
    DROP CONSTRAINT IF EXISTS chk_company_invoice_settings_default_paper_size,
    DROP CONSTRAINT IF EXISTS chk_company_invoice_settings_sales_paper_size,
    DROP CONSTRAINT IF EXISTS chk_company_invoice_settings_pos_paper_size,
    DROP CONSTRAINT IF EXISTS chk_company_invoice_settings_fuel_paper_size;

ALTER TABLE company_invoice_settings
    ADD CONSTRAINT chk_company_invoice_settings_default_paper_size
        CHECK (default_paper_size IN ('A4', 'A5', 'THERMAL_80MM', 'THERMAL_58MM')),
    ADD CONSTRAINT chk_company_invoice_settings_sales_paper_size
        CHECK (sales_paper_size IN ('A4', 'A5', 'THERMAL_80MM', 'THERMAL_58MM')),
    ADD CONSTRAINT chk_company_invoice_settings_pos_paper_size
        CHECK (pos_paper_size IN ('A4', 'A5', 'THERMAL_80MM', 'THERMAL_58MM')),
    ADD CONSTRAINT chk_company_invoice_settings_fuel_paper_size
        CHECK (fuel_paper_size IN ('A4', 'A5', 'THERMAL_80MM', 'THERMAL_58MM'));
