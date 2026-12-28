-- V113__add_excise_self_release_support.sql
-- Adds self-release Excise Duty (अन्तःशुल्क) support across companies, sales invoices, and purchase invoice lines.

ALTER TABLE public.companies
    ADD COLUMN IF NOT EXISTS excise_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS excise_license_no VARCHAR(80);

ALTER TABLE public.sales_invoices
    ADD COLUMN IF NOT EXISTS excise_amount NUMERIC(19,4) NOT NULL DEFAULT 0;

UPDATE public.sales_invoices si
SET excise_amount = COALESCE((
    SELECT SUM(sil.excise_amount)
    FROM public.sales_invoice_lines sil
    WHERE sil.sales_invoice_id = si.id
), 0)
WHERE EXISTS (
    SELECT 1
    FROM public.sales_invoice_lines sil
    WHERE sil.sales_invoice_id = si.id AND sil.excise_amount > 0
);

ALTER TABLE public.purchase_invoice_lines
    ADD COLUMN IF NOT EXISTS excise_amount NUMERIC(18,2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS excise_claim_back BOOLEAN NOT NULL DEFAULT FALSE;
