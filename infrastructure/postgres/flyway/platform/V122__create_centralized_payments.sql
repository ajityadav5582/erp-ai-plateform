-- V122__create_centralized_payments.sql
-- Adds centralized Nepal digital payment gateway configuration, payment transaction intents,
-- and idempotent provider webhook logs for eSewa, Khalti, Fonepay Dynamic QR, and Bank Transfer.

CREATE TABLE IF NOT EXISTS public.tenant_payment_configs (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    branch_id BIGINT NULL,
    provider VARCHAR(32) NOT NULL CHECK (provider IN ('ESEWA', 'KHALTI', 'FONEPAY', 'BANK_TRANSFER')),
    mode VARCHAR(16) NOT NULL DEFAULT 'SANDBOX' CHECK (mode IN ('SANDBOX', 'LIVE')),
    qr_mode VARCHAR(32) NOT NULL DEFAULT 'DYNAMIC_API' CHECK (qr_mode IN ('DYNAMIC_API', 'STATIC_QR', 'NOT_APPLICABLE')),
    merchant_code VARCHAR(128),
    terminal_id VARCHAR(128),
    api_username VARCHAR(128),
    encrypted_secret_key VARCHAR(1024),
    static_qr_payload TEXT,
    bank_account_name VARCHAR(200),
    bank_account_number VARCHAR(100),
    bank_name VARCHAR(200),
    clearing_account_id BIGINT,
    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    last_verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255),
    updated_by VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_tenant_payment_configs_scope_provider
    ON public.tenant_payment_configs (tenant_id, company_id, COALESCE(branch_id, 0), provider);

CREATE INDEX IF NOT EXISTS idx_tenant_payment_configs_scope
    ON public.tenant_payment_configs (tenant_id, company_id, enabled);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.table_constraints
        WHERE table_name = 'tenant_payment_configs'
          AND constraint_name = 'fk_tenant_payment_configs_company'
    ) THEN
        ALTER TABLE public.tenant_payment_configs
            ADD CONSTRAINT fk_tenant_payment_configs_company
            FOREIGN KEY (company_id) REFERENCES public.companies(id) ON DELETE RESTRICT;
    END IF;
EXCEPTION WHEN others THEN
    NULL;
END $$;

CREATE TABLE IF NOT EXISTS public.payment_transactions (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    branch_id BIGINT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    provider VARCHAR(32) NOT NULL CHECK (provider IN ('ESEWA', 'KHALTI', 'FONEPAY', 'BANK_TRANSFER')),
    source_type VARCHAR(32) NOT NULL CHECK (source_type IN ('POS_ORDER', 'RESTAURANT_TABLE', 'SALES_INVOICE', 'CUSTOMER_RECEIPT', 'ADMIN_SMOKE_TEST')),
    source_id BIGINT,
    internal_ref VARCHAR(128) NOT NULL,
    provider_ref VARCHAR(255),
    amount NUMERIC(19,2) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'NPR',
    status VARCHAR(32) NOT NULL DEFAULT 'INITIATED' CHECK (status IN ('INITIATED', 'PENDING', 'CONFIRMED', 'FAILED', 'EXPIRED', 'CANCELLED', 'REFUNDED')),
    qr_payload TEXT,
    redirect_url TEXT,
    expires_at TIMESTAMPTZ,
    raw_request_sanitized JSONB,
    raw_response_sanitized JSONB,
    verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255),
    updated_by VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_payment_transactions_idempotency UNIQUE (idempotency_key),
    CONSTRAINT uq_payment_transactions_internal_ref UNIQUE (internal_ref)
);

CREATE INDEX IF NOT EXISTS idx_payment_transactions_scope_status
    ON public.payment_transactions (tenant_id, company_id, branch_id, status);

CREATE INDEX IF NOT EXISTS idx_payment_transactions_source
    ON public.payment_transactions (tenant_id, company_id, source_type, source_id);

CREATE INDEX IF NOT EXISTS idx_payment_transactions_provider_ref
    ON public.payment_transactions (provider, provider_ref);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.table_constraints
        WHERE table_name = 'payment_transactions'
          AND constraint_name = 'fk_payment_transactions_company'
    ) THEN
        ALTER TABLE public.payment_transactions
            ADD CONSTRAINT fk_payment_transactions_company
            FOREIGN KEY (company_id) REFERENCES public.companies(id) ON DELETE RESTRICT;
    END IF;
EXCEPTION WHEN others THEN
    NULL;
END $$;

CREATE TABLE IF NOT EXISTS public.payment_webhook_events (
    id BIGSERIAL PRIMARY KEY,
    provider VARCHAR(32) NOT NULL CHECK (provider IN ('ESEWA', 'KHALTI', 'FONEPAY', 'BANK_TRANSFER')),
    event_id VARCHAR(255),
    provider_ref VARCHAR(255),
    signature_valid BOOLEAN NOT NULL DEFAULT FALSE,
    payload_jsonb JSONB,
    processed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_payment_webhook_events_provider_event
    ON public.payment_webhook_events (provider, event_id)
    WHERE event_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_payment_webhook_events_provider_ref
    ON public.payment_webhook_events (provider, provider_ref);

