-- Persist vendor post-dated cheque details and lifecycle statuses.
ALTER TABLE supplier_payments
    ADD COLUMN IF NOT EXISTS cheque_date DATE,
    ADD COLUMN IF NOT EXISTS bounce_reason VARCHAR(500);

ALTER TABLE supplier_payments DROP CONSTRAINT IF EXISTS chk_supplier_payments_status;
ALTER TABLE supplier_payments ADD CONSTRAINT chk_supplier_payments_status
    CHECK (status IN ('POSTED', 'PENDING_CLEARANCE', 'BOUNCED', 'CANCELLED'));
