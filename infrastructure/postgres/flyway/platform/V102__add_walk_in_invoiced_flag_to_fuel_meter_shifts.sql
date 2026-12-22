-- V102__add_walk_in_invoiced_flag_to_fuel_meter_shifts.sql
-- Add walk_in_invoiced flag to fuel_meter_shifts to track whether walk-in fuel sales
-- have been reconciled into sales_invoices for VAT-201 / Annex 5 visibility.

ALTER TABLE IF EXISTS fuel_meter_shifts ADD COLUMN IF NOT EXISTS walk_in_invoiced BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX IF NOT EXISTS idx_fuel_shifts_walk_in_invoiced ON fuel_meter_shifts (tenant_id, company_id, walk_in_invoiced, status);
