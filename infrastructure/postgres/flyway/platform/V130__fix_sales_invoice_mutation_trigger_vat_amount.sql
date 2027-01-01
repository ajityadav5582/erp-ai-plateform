-- ============================================================================
-- V130__fix_sales_invoice_mutation_trigger_vat_amount.sql
--
-- Repairs prevent_sales_invoice_mutation(): on UPDATE of sales_invoice_lines
-- the trigger referenced NEW.vat_amount / OLD.vat_amount, which does not exist
-- on that table (sales_invoice_lines has vat_rate, vat_type and excise_amount).
-- This raised "record \"new\" has no field \"vat_amount\"" and turned the
-- POST /api/v1/sales/invoices/{id}/issue call into HTTP 500.
--
-- The line table also gains free_qty in V129; both that column and excise_amount
-- (V106) are read through jsonb keys so the trigger body parses and evaluates
-- even on a database where a later column has not been applied.
-- ============================================================================

CREATE OR REPLACE FUNCTION prevent_sales_invoice_mutation()
RETURNS TRIGGER AS $$
DECLARE
    parent_status text;
    line_old jsonb;
    line_new jsonb;
    old_excise numeric;
    new_excise numeric;
    old_free_qty numeric;
    new_free_qty numeric;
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
                   OR NEW.subtotal_amount IS DISTINCT FROM OLD.subtotal_amount
                   OR NEW.excise_amount IS DISTINCT FROM OLD.excise_amount
                   OR NEW.taxable_amount IS DISTINCT FROM OLD.taxable_amount
                   OR NEW.vat_amount IS DISTINCT FROM OLD.vat_amount
                   OR NEW.exempt_amount IS DISTINCT FROM OLD.exempt_amount
                   OR NEW.zero_rated_amount IS DISTINCT FROM OLD.zero_rated_amount
                   OR NEW.invoice_number IS DISTINCT FROM OLD.invoice_number
                   OR NEW.invoice_date IS DISTINCT FROM OLD.invoice_date
                   OR NEW.transaction_date IS DISTINCT FROM OLD.transaction_date
                   OR NEW.customer_pan_number IS DISTINCT FROM OLD.customer_pan_number
                   OR NEW.fiscal_year_id IS DISTINCT FROM OLD.fiscal_year_id THEN
                    RAISE EXCEPTION 'Nepal IRD Compliance Violation: Committed sales invoices are immutable.' USING ERRCODE = 'P0001';
                END IF;

                IF NEW.status IS DISTINCT FROM OLD.status THEN
                    IF OLD.status = 'CANCELLED' THEN
                        RAISE EXCEPTION 'Nepal IRD Compliance Violation: Committed sales invoices are immutable.' USING ERRCODE = 'P0001';
                    ELSIF NOT (
                        (OLD.status IN ('ISSUED', 'PARTIALLY_PAID', 'PAID')
                            AND NEW.status IN ('ISSUED', 'PARTIALLY_PAID', 'PAID'))
                        OR (OLD.status = 'ISSUED'
                            AND NEW.status = 'CANCELLED'
                            AND COALESCE(NEW.paid_amount, 0) = 0)
                    ) THEN
                        RAISE EXCEPTION 'Nepal IRD Compliance Violation: Committed sales invoices are immutable.' USING ERRCODE = 'P0001';
                    END IF;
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
                -- sales_invoice_lines has no vat_amount column. Its tax/quantity columns
                -- are vat_rate, vat_type, excise_amount (V106) and free_qty (V129).
                -- The last two are read via jsonb so the trigger stays valid even if a
                -- later migration has not been applied yet (missing key -> NULL -> 0).
                line_old := to_jsonb(OLD);
                line_new := to_jsonb(NEW);
                old_excise := COALESCE((line_old ->> 'excise_amount')::numeric, 0);
                new_excise := COALESCE((line_new ->> 'excise_amount')::numeric, 0);
                old_free_qty := COALESCE((line_old ->> 'free_qty')::numeric, 0);
                new_free_qty := COALESCE((line_new ->> 'free_qty')::numeric, 0);

                IF NEW.quantity IS DISTINCT FROM OLD.quantity
                   OR NEW.unit_price IS DISTINCT FROM OLD.unit_price
                   OR NEW.line_amount IS DISTINCT FROM OLD.line_amount
                   OR NEW.vat_rate IS DISTINCT FROM OLD.vat_rate
                   OR NEW.vat_type IS DISTINCT FROM OLD.vat_type
                   OR old_excise IS DISTINCT FROM new_excise
                   OR old_free_qty IS DISTINCT FROM new_free_qty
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