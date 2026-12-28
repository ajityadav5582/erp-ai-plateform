-- V114__add_stock_valuation_method_to_companies.sql
-- Adds fiscal-year-locked stock valuation method (WEIGHTED_AVERAGE / FIFO) to public.companies.

ALTER TABLE public.companies
    ADD COLUMN IF NOT EXISTS stock_valuation_method VARCHAR(24) NOT NULL DEFAULT 'WEIGHTED_AVERAGE',
    ADD COLUMN IF NOT EXISTS stock_valuation_locked_fy_id BIGINT;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_companies_stock_valuation_method'
    ) THEN
        ALTER TABLE public.companies
            ADD CONSTRAINT chk_companies_stock_valuation_method
            CHECK (stock_valuation_method IN ('WEIGHTED_AVERAGE', 'FIFO'));
    END IF;
END $$;
