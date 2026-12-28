-- V110__add_transaction_date_and_print_paper_size.sql
-- Adds separate transaction_date (AD/BS) and print_paper_size locking on sales_invoices,
-- plus print_paper_size locking on pos_transactions for Nepal IRD compliance.

ALTER TABLE public.sales_invoices
    ADD COLUMN IF NOT EXISTS transaction_date DATE,
    ADD COLUMN IF NOT EXISTS transaction_date_np VARCHAR(10),
    ADD COLUMN IF NOT EXISTS print_paper_size VARCHAR(16);

UPDATE public.sales_invoices
SET transaction_date = invoice_date
WHERE transaction_date IS NULL
  AND invoice_date IS NOT NULL;

UPDATE public.sales_invoices
SET transaction_date_np = LEFT(invoice_date_np, 10)
WHERE transaction_date_np IS NULL
  AND invoice_date_np IS NOT NULL;

ALTER TABLE public.sales_invoices
    DROP CONSTRAINT IF EXISTS chk_sales_invoices_print_paper_size;

ALTER TABLE public.sales_invoices
    ADD CONSTRAINT chk_sales_invoices_print_paper_size
        CHECK (print_paper_size IS NULL OR print_paper_size IN ('A4', 'A5', 'THERMAL_80MM'));

ALTER TABLE public.pos_transactions
    ADD COLUMN IF NOT EXISTS print_paper_size VARCHAR(16);

ALTER TABLE public.pos_transactions
    DROP CONSTRAINT IF EXISTS chk_pos_transactions_print_paper_size;

ALTER TABLE public.pos_transactions
    ADD CONSTRAINT chk_pos_transactions_print_paper_size
        CHECK (print_paper_size IS NULL OR print_paper_size IN ('A4', 'A5', 'THERMAL_80MM'));
