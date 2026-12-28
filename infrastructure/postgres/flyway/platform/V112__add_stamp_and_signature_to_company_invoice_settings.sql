-- V112__add_stamp_and_signature_to_company_invoice_settings.sql
-- Per-company digital stamp & signature storage, size, placement toggles, and audit metadata.

ALTER TABLE public.company_invoice_settings
    ADD COLUMN IF NOT EXISTS stamp_image_url TEXT,
    ADD COLUMN IF NOT EXISTS signature_image_url TEXT,
    ADD COLUMN IF NOT EXISTS stamp_signature_size VARCHAR(16) NOT NULL DEFAULT 'MEDIUM',
    ADD COLUMN IF NOT EXISTS stamp_on_invoices BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS stamp_on_receipts BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS stamp_on_notes BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS stamp_updated_by BIGINT,
    ADD COLUMN IF NOT EXISTS stamp_updated_at TIMESTAMPTZ;

ALTER TABLE public.company_invoice_settings
    DROP CONSTRAINT IF EXISTS chk_company_invoice_settings_stamp_size;

ALTER TABLE public.company_invoice_settings
    ADD CONSTRAINT chk_company_invoice_settings_stamp_size
        CHECK (stamp_signature_size IN ('SMALL', 'MEDIUM', 'LARGE'));
