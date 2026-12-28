-- V115__add_in_store_barcode_sequence.sql
-- Monotonic per-(tenant, company) sequence table for non-reusable in-store 20... EAN-13 barcodes.

CREATE TABLE IF NOT EXISTS public.barcode_sequences (
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    next_seq BIGINT NOT NULL DEFAULT 1,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT pk_barcode_sequences PRIMARY KEY (tenant_id, company_id)
);
