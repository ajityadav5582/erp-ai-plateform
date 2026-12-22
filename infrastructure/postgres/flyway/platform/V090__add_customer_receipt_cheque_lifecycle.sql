-- Company-specific account for unallocated customer receipt advances.
ALTER TABLE company_finance_configs
    ADD COLUMN IF NOT EXISTS default_customer_advance_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT;

-- Customer receipt post-dated cheque lifecycle fields.
ALTER TABLE customer_receipts
    ADD COLUMN IF NOT EXISTS cheque_date DATE,
    ADD COLUMN IF NOT EXISTS bounce_reason VARCHAR(500);

-- Keep the persisted status vocabulary aligned with ReceiptStatus.
ALTER TABLE customer_receipts DROP CONSTRAINT IF EXISTS chk_customer_receipts_status;
ALTER TABLE customer_receipts ADD CONSTRAINT chk_customer_receipts_status
    CHECK (status IN ('POSTED', 'PENDING_CLEARANCE', 'BOUNCED', 'CANCELLED'));
