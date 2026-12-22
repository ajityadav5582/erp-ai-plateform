-- Repeatable migration: fiscal audit logs table + immutability trigger
-- (moved from business/pos/audit/fiscal_audit_logs.sql)

CREATE TABLE IF NOT EXISTS fiscal_audit_logs (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    branch_id BIGINT,
    action_type VARCHAR(100) NOT NULL,
    entity_name VARCHAR(100) NOT NULL,
    entity_id VARCHAR(100) NOT NULL,
    user_id BIGINT,
    user_name VARCHAR(255),
    details_json TEXT,
    ip_address VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE OR REPLACE FUNCTION prevent_bill_mutation()
RETURNS TRIGGER AS $$
BEGIN
    IF current_setting('app.allow_test_purge', true) = 'on' THEN
        IF TG_OP = 'DELETE' THEN
            RETURN OLD;
        END IF;
        RETURN NEW;
    END IF;

    IF TG_OP = 'DELETE' THEN
        IF OLD.status = 'COMPLETED' THEN
            RAISE EXCEPTION 'Nepal IRD Compliance Violation: Committed invoices are immutable.' USING ERRCODE = 'P0001';
        END IF;
        RETURN OLD;
    END IF;

    IF TG_OP = 'UPDATE' THEN
        IF OLD.status = 'COMPLETED' AND (
            NEW.total_amount IS DISTINCT FROM OLD.total_amount OR
            NEW.taxable_amount IS DISTINCT FROM OLD.taxable_amount OR
            NEW.vat_amount IS DISTINCT FROM OLD.vat_amount OR
            NEW.transaction_number IS DISTINCT FROM OLD.transaction_number
        ) THEN
            RAISE EXCEPTION 'Nepal IRD Compliance Violation: Committed invoices are immutable.' USING ERRCODE = 'P0001';
        END IF;
        RETURN NEW;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_prevent_bill_mutation ON pos_transactions;
CREATE TRIGGER trg_prevent_bill_mutation
BEFORE UPDATE OR DELETE ON pos_transactions
FOR EACH ROW
EXECUTE FUNCTION prevent_bill_mutation();

-- Nepal IRD: sales invoices and their lines are immutable once issued/paid/cancelled.
-- Only balance_amount (= 0 on cancel), paid_amount, cancelled_*, cbms_* may be updated.
CREATE OR REPLACE FUNCTION prevent_sales_invoice_mutation()
RETURNS TRIGGER AS $$
DECLARE
    parent_status text;
BEGIN
    IF current_setting('app.allow_test_purge', true) = 'on' THEN
        IF TG_OP = 'DELETE' THEN
            RETURN OLD;
        END IF;
        RETURN NEW;
    END IF;

    IF TG_TABLE_NAME = 'sales_invoices' THEN
        IF TG_OP = 'DELETE' THEN
            IF OLD.status IN ('ISSUED', 'PARTIALLY_PAID', 'PAID', 'CANCELLED') THEN
                RAISE EXCEPTION 'Nepal IRD Compliance Violation: Committed sales invoices are immutable.' USING ERRCODE = 'P0001';
            END IF;
            RETURN OLD;
        END IF;

        IF TG_OP = 'UPDATE' THEN
            IF OLD.status IN ('ISSUED', 'PARTIALLY_PAID', 'PAID', 'CANCELLED') THEN
                IF NEW.total_amount IS DISTINCT FROM OLD.total_amount
                   OR NEW.taxable_amount IS DISTINCT FROM OLD.taxable_amount
                   OR NEW.vat_amount IS DISTINCT FROM OLD.vat_amount
                   OR NEW.exempt_amount IS DISTINCT FROM OLD.exempt_amount
                   OR NEW.invoice_number IS DISTINCT FROM OLD.invoice_number
                   OR NEW.invoice_date IS DISTINCT FROM OLD.invoice_date
                   OR NEW.status IS DISTINCT FROM OLD.status THEN
                    RAISE EXCEPTION 'Nepal IRD Compliance Violation: Committed sales invoices are immutable.' USING ERRCODE = 'P0001';
                END IF;
            END IF;
            RETURN NEW;
        END IF;
    END IF;

    IF TG_TABLE_NAME = 'sales_invoice_lines' THEN
        IF TG_OP = 'DELETE' THEN
            SELECT i.status INTO parent_status
            FROM sales_invoices i WHERE i.id = OLD.sales_invoice_id;
            IF parent_status IN ('ISSUED', 'PARTIALLY_PAID', 'PAID', 'CANCELLED') THEN
                RAISE EXCEPTION 'Nepal IRD Compliance Violation: Committed sales invoice lines are immutable.' USING ERRCODE = 'P0001';
            END IF;
            RETURN OLD;
        END IF;

        IF TG_OP = 'UPDATE' THEN
            SELECT i.status INTO parent_status
            FROM sales_invoices i WHERE i.id = NEW.sales_invoice_id;
            IF parent_status IN ('ISSUED', 'PARTIALLY_PAID', 'PAID', 'CANCELLED') THEN
                IF NEW.quantity IS DISTINCT FROM OLD.quantity
                   OR NEW.unit_price IS DISTINCT FROM OLD.unit_price
                   OR NEW.line_amount IS DISTINCT FROM OLD.line_amount
                   OR NEW.vat_amount IS DISTINCT FROM OLD.vat_amount
                   OR NEW.item_code IS DISTINCT FROM OLD.item_code THEN
                    RAISE EXCEPTION 'Nepal IRD Compliance Violation: Committed sales invoice lines are immutable.' USING ERRCODE = 'P0001';
                END IF;
            END IF;
            RETURN NEW;
        END IF;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_prevent_sales_invoice_mutation ON sales_invoices;
CREATE TRIGGER trg_prevent_sales_invoice_mutation
BEFORE UPDATE OR DELETE ON sales_invoices
FOR EACH ROW
EXECUTE FUNCTION prevent_sales_invoice_mutation();

DROP TRIGGER IF EXISTS trg_prevent_sales_invoice_line_mutation ON sales_invoice_lines;
CREATE TRIGGER trg_prevent_sales_invoice_line_mutation
BEFORE UPDATE OR DELETE ON sales_invoice_lines
FOR EACH ROW
EXECUTE FUNCTION prevent_sales_invoice_mutation();
