-- V109__add_invoice_type_to_pos_transactions.sql
-- Adds Nepal IRD invoice_type classification to public.pos_transactions matching SalesInvoice types.

ALTER TABLE public.pos_transactions
    ADD COLUMN IF NOT EXISTS invoice_type VARCHAR(40) NOT NULL DEFAULT 'TAX_INVOICE';

ALTER TABLE public.pos_transactions
    DROP CONSTRAINT IF EXISTS chk_pos_transactions_invoice_type;

ALTER TABLE public.pos_transactions
    ADD CONSTRAINT chk_pos_transactions_invoice_type
        CHECK (invoice_type IN ('TAX_INVOICE', 'ABBREVIATED_TAX_INVOICE', 'PAN_INVOICE'));

UPDATE public.pos_transactions
SET invoice_type = 'PAN_INVOICE'
WHERE is_tax_invoice = FALSE
  AND invoice_type = 'TAX_INVOICE';
