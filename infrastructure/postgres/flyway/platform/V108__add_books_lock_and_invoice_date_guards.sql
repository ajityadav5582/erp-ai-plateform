-- V108__add_books_lock_and_invoice_date_guards.sql
-- Adds Books Start Date and Books Lock Date to public.companies, and chronological invoice lookup index on public.sales_invoices.

ALTER TABLE public.companies
    ADD COLUMN IF NOT EXISTS books_start_date DATE,
    ADD COLUMN IF NOT EXISTS books_lock_date DATE;

CREATE INDEX IF NOT EXISTS idx_sales_invoices_chrono_lookup
    ON public.sales_invoices (company_id, branch_id, fiscal_year_id, invoice_date DESC)
    WHERE status IN ('ISSUED', 'PARTIALLY_PAID', 'PAID')
      AND invoice_number IS NOT NULL;
