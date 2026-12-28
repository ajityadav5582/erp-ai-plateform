-- Chunk 12: Opt-in Imports (Pragyapan Patra) and Volume/Weight Landed Cost Splitting

ALTER TABLE public.purchase_invoices
    ADD COLUMN IF NOT EXISTS is_import BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS customs_declaration_no VARCHAR(80),
    ADD COLUMN IF NOT EXISTS customs_declaration_date DATE,
    ADD COLUMN IF NOT EXISTS customs_declaration_date_np VARCHAR(10);

ALTER TABLE public.goods_receipts
    ADD COLUMN IF NOT EXISTS is_import BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS customs_declaration_no VARCHAR(80),
    ADD COLUMN IF NOT EXISTS customs_declaration_date DATE,
    ADD COLUMN IF NOT EXISTS customs_declaration_date_np VARCHAR(10);

ALTER TABLE public.purchase_invoice_lines
    ADD COLUMN IF NOT EXISTS customs_value NUMERIC(18,2),
    ADD COLUMN IF NOT EXISTS customs_duty NUMERIC(18,2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS volume_cbm NUMERIC(18,4) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS weight_kg NUMERIC(18,4) NOT NULL DEFAULT 0;

ALTER TABLE public.goods_receipt_lines
    ADD COLUMN IF NOT EXISTS customs_value NUMERIC(18,2),
    ADD COLUMN IF NOT EXISTS customs_duty NUMERIC(18,2) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS volume_cbm NUMERIC(18,4) NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS weight_kg NUMERIC(18,4) NOT NULL DEFAULT 0;
