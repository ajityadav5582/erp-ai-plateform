-- V096: Idempotent schema repair for stock_transfers, stock_transfer_lines, and document_sequences

CREATE TABLE IF NOT EXISTS stock_transfers (
    id                       BIGSERIAL PRIMARY KEY,
    tenant_id                BIGINT       NOT NULL,
    company_id               BIGINT       NOT NULL,
    transfer_number          VARCHAR(50)  NOT NULL,
    transfer_date            DATE         NOT NULL,
    source_warehouse_id      BIGINT       NOT NULL,
    destination_warehouse_id BIGINT       NOT NULL,
    status                   VARCHAR(30)  NOT NULL DEFAULT 'DRAFT',
    dispatched_at            TIMESTAMPTZ,
    dispatched_by            VARCHAR(100),
    received_at              TIMESTAMPTZ,
    received_by              VARCHAR(100),
    cancelled_at             TIMESTAMPTZ,
    cancelled_by             VARCHAR(100),
    cancellation_reason      VARCHAR(500),
    vehicle_number           VARCHAR(50),
    driver_name              VARCHAR(150),
    driver_phone             VARCHAR(50),
    notes                    VARCHAR(500),
    created_at               TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    created_by               VARCHAR(100),
    updated_by               VARCHAR(100),
    version                  BIGINT       NOT NULL DEFAULT 0
);

ALTER TABLE IF EXISTS stock_transfers
    ADD COLUMN IF NOT EXISTS tenant_id                BIGINT,
    ADD COLUMN IF NOT EXISTS company_id               BIGINT,
    ADD COLUMN IF NOT EXISTS transfer_number          VARCHAR(50),
    ADD COLUMN IF NOT EXISTS transfer_date            DATE,
    ADD COLUMN IF NOT EXISTS source_warehouse_id      BIGINT,
    ADD COLUMN IF NOT EXISTS destination_warehouse_id BIGINT,
    ADD COLUMN IF NOT EXISTS status                   VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    ADD COLUMN IF NOT EXISTS dispatched_at            TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS dispatched_by            VARCHAR(100),
    ADD COLUMN IF NOT EXISTS received_at              TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS received_by              VARCHAR(100),
    ADD COLUMN IF NOT EXISTS cancelled_at             TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS cancelled_by             VARCHAR(100),
    ADD COLUMN IF NOT EXISTS cancellation_reason      VARCHAR(500),
    ADD COLUMN IF NOT EXISTS vehicle_number           VARCHAR(50),
    ADD COLUMN IF NOT EXISTS driver_name              VARCHAR(150),
    ADD COLUMN IF NOT EXISTS driver_phone             VARCHAR(50),
    ADD COLUMN IF NOT EXISTS notes                    VARCHAR(500),
    ADD COLUMN IF NOT EXISTS created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ADD COLUMN IF NOT EXISTS updated_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ADD COLUMN IF NOT EXISTS created_by               VARCHAR(100),
    ADD COLUMN IF NOT EXISTS updated_by               VARCHAR(100),
    ADD COLUMN IF NOT EXISTS version                  BIGINT NOT NULL DEFAULT 0;

UPDATE stock_transfers
SET created_by = COALESCE(created_by, 'system'),
    updated_by = COALESCE(updated_by, 'system'),
    version    = COALESCE(version, 0),
    status     = COALESCE(status, 'DRAFT')
WHERE created_by IS NULL
   OR updated_by IS NULL
   OR version IS NULL
   OR status IS NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_stock_transfers_number
    ON stock_transfers (tenant_id, company_id, transfer_number);

CREATE INDEX IF NOT EXISTS idx_stock_transfers_company_status
    ON stock_transfers (tenant_id, company_id, status);

CREATE INDEX IF NOT EXISTS idx_stock_transfers_source_wh
    ON stock_transfers (source_warehouse_id);

CREATE INDEX IF NOT EXISTS idx_stock_transfers_dest_wh
    ON stock_transfers (destination_warehouse_id);

CREATE TABLE IF NOT EXISTS stock_transfer_lines (
    id                  BIGSERIAL PRIMARY KEY,
    tenant_id           BIGINT         NOT NULL,
    company_id          BIGINT         NOT NULL,
    stock_transfer_id   BIGINT         NOT NULL REFERENCES stock_transfers (id) ON DELETE CASCADE,
    line_number         INT            NOT NULL,
    item_id             BIGINT         NOT NULL,
    uom_id              BIGINT,
    uom_code            VARCHAR(30),
    requested_quantity  NUMERIC(18, 4) NOT NULL,
    dispatched_quantity NUMERIC(18, 4),
    received_quantity   NUMERIC(18, 4),
    unit_cost           NUMERIC(18, 4),
    notes               VARCHAR(500),
    created_at          TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    created_by          VARCHAR(100),
    updated_by          VARCHAR(100),
    version             BIGINT         NOT NULL DEFAULT 0
);

ALTER TABLE IF EXISTS stock_transfer_lines
    ADD COLUMN IF NOT EXISTS tenant_id           BIGINT,
    ADD COLUMN IF NOT EXISTS company_id          BIGINT,
    ADD COLUMN IF NOT EXISTS stock_transfer_id   BIGINT,
    ADD COLUMN IF NOT EXISTS line_number         INT,
    ADD COLUMN IF NOT EXISTS item_id             BIGINT,
    ADD COLUMN IF NOT EXISTS uom_id              BIGINT,
    ADD COLUMN IF NOT EXISTS uom_code            VARCHAR(30),
    ADD COLUMN IF NOT EXISTS requested_quantity  NUMERIC(18, 4),
    ADD COLUMN IF NOT EXISTS dispatched_quantity NUMERIC(18, 4),
    ADD COLUMN IF NOT EXISTS received_quantity   NUMERIC(18, 4),
    ADD COLUMN IF NOT EXISTS unit_cost           NUMERIC(18, 4),
    ADD COLUMN IF NOT EXISTS notes               VARCHAR(500),
    ADD COLUMN IF NOT EXISTS created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ADD COLUMN IF NOT EXISTS updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ADD COLUMN IF NOT EXISTS created_by          VARCHAR(100),
    ADD COLUMN IF NOT EXISTS updated_by          VARCHAR(100),
    ADD COLUMN IF NOT EXISTS version             BIGINT NOT NULL DEFAULT 0;

UPDATE stock_transfer_lines
SET created_by = COALESCE(created_by, 'system'),
    updated_by = COALESCE(updated_by, 'system'),
    version    = COALESCE(version, 0)
WHERE created_by IS NULL
   OR updated_by IS NULL
   OR version IS NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_stock_transfer_lines_line
    ON stock_transfer_lines (stock_transfer_id, line_number);

CREATE INDEX IF NOT EXISTS idx_stock_transfer_lines_transfer
    ON stock_transfer_lines (stock_transfer_id);

CREATE TABLE IF NOT EXISTS document_sequences (
    id                BIGSERIAL PRIMARY KEY,
    tenant_id         BIGINT      NOT NULL,
    company_id        BIGINT      NOT NULL,
    document_type     VARCHAR(60) NOT NULL,
    period_key        VARCHAR(20) NOT NULL,
    current_value     BIGINT      NOT NULL DEFAULT 0,
    last_allocated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_by        VARCHAR(100),
    updated_by        VARCHAR(100),
    version           BIGINT      NOT NULL DEFAULT 0
);

ALTER TABLE IF EXISTS document_sequences
    ADD COLUMN IF NOT EXISTS tenant_id         BIGINT,
    ADD COLUMN IF NOT EXISTS company_id        BIGINT,
    ADD COLUMN IF NOT EXISTS document_type     VARCHAR(60),
    ADD COLUMN IF NOT EXISTS period_key        VARCHAR(20),
    ADD COLUMN IF NOT EXISTS current_value     BIGINT      NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS last_allocated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ADD COLUMN IF NOT EXISTS created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ADD COLUMN IF NOT EXISTS updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ADD COLUMN IF NOT EXISTS created_by        VARCHAR(100),
    ADD COLUMN IF NOT EXISTS updated_by        VARCHAR(100),
    ADD COLUMN IF NOT EXISTS version           BIGINT      NOT NULL DEFAULT 0;

UPDATE document_sequences
SET created_by    = COALESCE(created_by, 'system'),
    updated_by    = COALESCE(updated_by, 'system'),
    version       = COALESCE(version, 0),
    current_value = COALESCE(current_value, 0)
WHERE created_by IS NULL
   OR updated_by IS NULL
   OR version IS NULL
   OR current_value IS NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_document_sequences_scope
    ON document_sequences (tenant_id, company_id, document_type, period_key);
