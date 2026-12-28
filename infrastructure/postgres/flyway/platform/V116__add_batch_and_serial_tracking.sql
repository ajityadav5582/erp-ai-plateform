-- Chunk 11: Opt-in Batch/Expiry (FEFO) and Serial Number + Warranty tracking

CREATE TABLE IF NOT EXISTS public.item_batches (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    branch_id BIGINT NOT NULL,
    item_id BIGINT NOT NULL REFERENCES public.items(id),
    batch_number VARCHAR(100) NOT NULL,
    manufactured_date DATE,
    expiry_date DATE,
    quantity_on_hand NUMERIC(18,4) NOT NULL DEFAULT 0,
    unit_cost NUMERIC(19,4) NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_item_batches_unique UNIQUE (tenant_id, company_id, branch_id, item_id, batch_number)
);

CREATE INDEX IF NOT EXISTS idx_item_batches_fefo
    ON public.item_batches (tenant_id, company_id, branch_id, item_id, expiry_date ASC NULLS LAST);

CREATE TABLE IF NOT EXISTS public.item_serial_numbers (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    branch_id BIGINT NOT NULL,
    item_id BIGINT NOT NULL REFERENCES public.items(id),
    serial_number VARCHAR(120) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'IN_STOCK'
        CHECK (status IN ('IN_STOCK', 'SOLD', 'RETURNED', 'WRITTEN_OFF')),
    unit_cost NUMERIC(19,4) NOT NULL DEFAULT 0,
    purchase_invoice_id BIGINT,
    sales_invoice_id BIGINT,
    sold_at DATE,
    warranty_until DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_item_serial_unique UNIQUE (tenant_id, company_id, item_id, serial_number)
);

CREATE INDEX IF NOT EXISTS idx_item_serial_numbers_lookup
    ON public.item_serial_numbers (tenant_id, company_id, item_id, status);

ALTER TABLE public.goods_receipt_lines
    ADD COLUMN IF NOT EXISTS manufactured_date DATE;

ALTER TABLE public.sales_invoice_lines
    ADD COLUMN IF NOT EXISTS batch_number VARCHAR(100),
    ADD COLUMN IF NOT EXISTS expiry_date DATE,
    ADD COLUMN IF NOT EXISTS serial_number VARCHAR(120),
    ADD COLUMN IF NOT EXISTS warranty_until DATE;
