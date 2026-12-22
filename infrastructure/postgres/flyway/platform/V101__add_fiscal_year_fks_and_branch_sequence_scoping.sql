-- V101__add_fiscal_year_fks_and_branch_sequence_scoping.sql
-- Phase 2 (P1): Add missing fiscal_year_id columns, backfill all operational tables
-- from company_fiscal_years(id), add FK constraints, and scope document sequences by branch_id.

-- ---------------------------------------------------------------------------
-- stock_adjustments
-- ---------------------------------------------------------------------------
ALTER TABLE IF EXISTS stock_adjustments ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
DO $$
BEGIN
    IF to_regclass('public.stock_adjustments') IS NOT NULL THEN
        CREATE INDEX IF NOT EXISTS idx_stock_adj_fy ON stock_adjustments (tenant_id, company_id, fiscal_year_id);
        UPDATE stock_adjustments t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND (adjustment_date) >= cfy.start_date_ad
                  AND (adjustment_date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_stock_adjustments_fiscal_year'
              AND conrelid = 'public.stock_adjustments'::regclass
        ) THEN
            ALTER TABLE stock_adjustments
                ADD CONSTRAINT fk_stock_adjustments_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE stock_adjustments VALIDATE CONSTRAINT fk_stock_adjustments_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- stock_transfers
-- ---------------------------------------------------------------------------
ALTER TABLE IF EXISTS stock_transfers ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
DO $$
BEGIN
    IF to_regclass('public.stock_transfers') IS NOT NULL THEN
        CREATE INDEX IF NOT EXISTS idx_stock_transfers_fy ON stock_transfers (tenant_id, company_id, fiscal_year_id);
        UPDATE stock_transfers t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND (transfer_date) >= cfy.start_date_ad
                  AND (transfer_date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_stock_transfers_fiscal_year'
              AND conrelid = 'public.stock_transfers'::regclass
        ) THEN
            ALTER TABLE stock_transfers
                ADD CONSTRAINT fk_stock_transfers_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE stock_transfers VALIDATE CONSTRAINT fk_stock_transfers_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- pos_invoices
-- ---------------------------------------------------------------------------
ALTER TABLE IF EXISTS pos_invoices ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
DO $$
BEGIN
    IF to_regclass('public.pos_invoices') IS NOT NULL THEN
        CREATE INDEX IF NOT EXISTS idx_pos_invoices_fy ON pos_invoices (tenant_id, company_id, fiscal_year_id);
        UPDATE pos_invoices t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND ((created_at AT TIME ZONE 'Asia/Kathmandu')::date) >= cfy.start_date_ad
                  AND ((created_at AT TIME ZONE 'Asia/Kathmandu')::date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_pos_invoices_fiscal_year'
              AND conrelid = 'public.pos_invoices'::regclass
        ) THEN
            ALTER TABLE pos_invoices
                ADD CONSTRAINT fk_pos_invoices_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE pos_invoices VALIDATE CONSTRAINT fk_pos_invoices_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- ird_sync_outbox
-- ---------------------------------------------------------------------------
ALTER TABLE IF EXISTS ird_sync_outbox ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
DO $$
BEGIN
    IF to_regclass('public.ird_sync_outbox') IS NOT NULL THEN
        CREATE INDEX IF NOT EXISTS idx_ird_outbox_fy ON ird_sync_outbox (tenant_id, company_id, fiscal_year_id);
        UPDATE ird_sync_outbox t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND ((created_at AT TIME ZONE 'Asia/Kathmandu')::date) >= cfy.start_date_ad
                  AND ((created_at AT TIME ZONE 'Asia/Kathmandu')::date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_ird_sync_outbox_fiscal_year'
              AND conrelid = 'public.ird_sync_outbox'::regclass
        ) THEN
            ALTER TABLE ird_sync_outbox
                ADD CONSTRAINT fk_ird_sync_outbox_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE ird_sync_outbox VALIDATE CONSTRAINT fk_ird_sync_outbox_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- pos_transactions
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF to_regclass('public.pos_transactions') IS NOT NULL THEN
        ALTER TABLE pos_transactions ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
        CREATE INDEX IF NOT EXISTS idx_pos_transactions_fy ON pos_transactions (tenant_id, company_id, fiscal_year_id);
        UPDATE pos_transactions t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND (transaction_date) >= cfy.start_date_ad
                  AND (transaction_date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_pos_transactions_fiscal_year'
              AND conrelid = 'public.pos_transactions'::regclass
        ) THEN
            ALTER TABLE pos_transactions
                ADD CONSTRAINT fk_pos_transactions_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE pos_transactions VALIDATE CONSTRAINT fk_pos_transactions_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- pos_sessions
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF to_regclass('public.pos_sessions') IS NOT NULL THEN
        ALTER TABLE pos_sessions ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
        CREATE INDEX IF NOT EXISTS idx_pos_sessions_fy ON pos_sessions (tenant_id, company_id, fiscal_year_id);
        UPDATE pos_sessions t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND ((opened_at AT TIME ZONE 'Asia/Kathmandu')::date) >= cfy.start_date_ad
                  AND ((opened_at AT TIME ZONE 'Asia/Kathmandu')::date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_pos_sessions_fiscal_year'
              AND conrelid = 'public.pos_sessions'::regclass
        ) THEN
            ALTER TABLE pos_sessions
                ADD CONSTRAINT fk_pos_sessions_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE pos_sessions VALIDATE CONSTRAINT fk_pos_sessions_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- sales_orders
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF to_regclass('public.sales_orders') IS NOT NULL THEN
        ALTER TABLE sales_orders ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
        CREATE INDEX IF NOT EXISTS idx_sales_orders_fy_scope ON sales_orders (tenant_id, company_id, fiscal_year_id);
        UPDATE sales_orders t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND (order_date) >= cfy.start_date_ad
                  AND (order_date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_sales_orders_fiscal_year'
              AND conrelid = 'public.sales_orders'::regclass
        ) THEN
            ALTER TABLE sales_orders
                ADD CONSTRAINT fk_sales_orders_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE sales_orders VALIDATE CONSTRAINT fk_sales_orders_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- sales_invoices
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF to_regclass('public.sales_invoices') IS NOT NULL THEN
        ALTER TABLE sales_invoices ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
        CREATE INDEX IF NOT EXISTS idx_sales_invoices_fy ON sales_invoices (tenant_id, company_id, fiscal_year_id);
        UPDATE sales_invoices t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND (invoice_date) >= cfy.start_date_ad
                  AND (invoice_date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_sales_invoices_fiscal_year'
              AND conrelid = 'public.sales_invoices'::regclass
        ) THEN
            ALTER TABLE sales_invoices
                ADD CONSTRAINT fk_sales_invoices_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE sales_invoices VALIDATE CONSTRAINT fk_sales_invoices_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- sales_deliveries
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF to_regclass('public.sales_deliveries') IS NOT NULL THEN
        ALTER TABLE sales_deliveries ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
        CREATE INDEX IF NOT EXISTS idx_sales_deliveries_fy ON sales_deliveries (tenant_id, company_id, fiscal_year_id);
        UPDATE sales_deliveries t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND (delivery_date) >= cfy.start_date_ad
                  AND (delivery_date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_sales_deliveries_fiscal_year'
              AND conrelid = 'public.sales_deliveries'::regclass
        ) THEN
            ALTER TABLE sales_deliveries
                ADD CONSTRAINT fk_sales_deliveries_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE sales_deliveries VALIDATE CONSTRAINT fk_sales_deliveries_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- sales_returns
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF to_regclass('public.sales_returns') IS NOT NULL THEN
        ALTER TABLE sales_returns ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
        CREATE INDEX IF NOT EXISTS idx_sales_returns_fy ON sales_returns (tenant_id, company_id, fiscal_year_id);
        UPDATE sales_returns t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND (return_date) >= cfy.start_date_ad
                  AND (return_date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_sales_returns_fiscal_year'
              AND conrelid = 'public.sales_returns'::regclass
        ) THEN
            ALTER TABLE sales_returns
                ADD CONSTRAINT fk_sales_returns_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE sales_returns VALIDATE CONSTRAINT fk_sales_returns_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- sales_quotations
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF to_regclass('public.sales_quotations') IS NOT NULL THEN
        ALTER TABLE sales_quotations ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
        CREATE INDEX IF NOT EXISTS idx_sales_quotations_fy ON sales_quotations (tenant_id, company_id, fiscal_year_id);
        UPDATE sales_quotations t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND (quotation_date) >= cfy.start_date_ad
                  AND (quotation_date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_sales_quotations_fiscal_year'
              AND conrelid = 'public.sales_quotations'::regclass
        ) THEN
            ALTER TABLE sales_quotations
                ADD CONSTRAINT fk_sales_quotations_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE sales_quotations VALIDATE CONSTRAINT fk_sales_quotations_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- customer_receipts
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF to_regclass('public.customer_receipts') IS NOT NULL THEN
        ALTER TABLE customer_receipts ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
        CREATE INDEX IF NOT EXISTS idx_customer_receipts_fy ON customer_receipts (tenant_id, company_id, fiscal_year_id);
        UPDATE customer_receipts t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND (receipt_date) >= cfy.start_date_ad
                  AND (receipt_date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_customer_receipts_fiscal_year'
              AND conrelid = 'public.customer_receipts'::regclass
        ) THEN
            ALTER TABLE customer_receipts
                ADD CONSTRAINT fk_customer_receipts_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE customer_receipts VALIDATE CONSTRAINT fk_customer_receipts_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- purchase_orders
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF to_regclass('public.purchase_orders') IS NOT NULL THEN
        ALTER TABLE purchase_orders ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
        CREATE INDEX IF NOT EXISTS idx_purchase_orders_fy_scope ON purchase_orders (tenant_id, company_id, fiscal_year_id);
        UPDATE purchase_orders t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND (order_date) >= cfy.start_date_ad
                  AND (order_date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_purchase_orders_fiscal_year'
              AND conrelid = 'public.purchase_orders'::regclass
        ) THEN
            ALTER TABLE purchase_orders
                ADD CONSTRAINT fk_purchase_orders_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE purchase_orders VALIDATE CONSTRAINT fk_purchase_orders_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- goods_receipts
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF to_regclass('public.goods_receipts') IS NOT NULL THEN
        ALTER TABLE goods_receipts ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
        CREATE INDEX IF NOT EXISTS idx_goods_receipts_fy_scope ON goods_receipts (tenant_id, company_id, fiscal_year_id);
        UPDATE goods_receipts t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND (receipt_date) >= cfy.start_date_ad
                  AND (receipt_date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_goods_receipts_fiscal_year'
              AND conrelid = 'public.goods_receipts'::regclass
        ) THEN
            ALTER TABLE goods_receipts
                ADD CONSTRAINT fk_goods_receipts_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE goods_receipts VALIDATE CONSTRAINT fk_goods_receipts_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- purchase_invoices
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF to_regclass('public.purchase_invoices') IS NOT NULL THEN
        ALTER TABLE purchase_invoices ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
        CREATE INDEX IF NOT EXISTS idx_purchase_invoices_fy ON purchase_invoices (tenant_id, company_id, fiscal_year_id);
        UPDATE purchase_invoices t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND (invoice_date) >= cfy.start_date_ad
                  AND (invoice_date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_purchase_invoices_fiscal_year'
              AND conrelid = 'public.purchase_invoices'::regclass
        ) THEN
            ALTER TABLE purchase_invoices
                ADD CONSTRAINT fk_purchase_invoices_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE purchase_invoices VALIDATE CONSTRAINT fk_purchase_invoices_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- purchase_returns
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF to_regclass('public.purchase_returns') IS NOT NULL THEN
        ALTER TABLE purchase_returns ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
        CREATE INDEX IF NOT EXISTS idx_purchase_returns_fy_scope ON purchase_returns (tenant_id, company_id, fiscal_year_id);
        UPDATE purchase_returns t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND (return_date) >= cfy.start_date_ad
                  AND (return_date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_purchase_returns_fiscal_year'
              AND conrelid = 'public.purchase_returns'::regclass
        ) THEN
            ALTER TABLE purchase_returns
                ADD CONSTRAINT fk_purchase_returns_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE purchase_returns VALIDATE CONSTRAINT fk_purchase_returns_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- supplier_payments
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF to_regclass('public.supplier_payments') IS NOT NULL THEN
        ALTER TABLE supplier_payments ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
        CREATE INDEX IF NOT EXISTS idx_supplier_payments_fy ON supplier_payments (tenant_id, company_id, fiscal_year_id);
        UPDATE supplier_payments t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND (payment_date) >= cfy.start_date_ad
                  AND (payment_date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_supplier_payments_fiscal_year'
              AND conrelid = 'public.supplier_payments'::regclass
        ) THEN
            ALTER TABLE supplier_payments
                ADD CONSTRAINT fk_supplier_payments_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE supplier_payments VALIDATE CONSTRAINT fk_supplier_payments_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- stock_movements
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF to_regclass('public.stock_movements') IS NOT NULL THEN
        ALTER TABLE stock_movements ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
        CREATE INDEX IF NOT EXISTS idx_stock_movements_fy_scope ON stock_movements (tenant_id, company_id, fiscal_year_id);
        UPDATE stock_movements t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND ((movement_date AT TIME ZONE 'Asia/Kathmandu')::date) >= cfy.start_date_ad
                  AND ((movement_date AT TIME ZONE 'Asia/Kathmandu')::date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_stock_movements_fiscal_year'
              AND conrelid = 'public.stock_movements'::regclass
        ) THEN
            ALTER TABLE stock_movements
                ADD CONSTRAINT fk_stock_movements_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE stock_movements VALIDATE CONSTRAINT fk_stock_movements_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- journal_vouchers
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF to_regclass('public.journal_vouchers') IS NOT NULL THEN
        ALTER TABLE journal_vouchers ADD COLUMN IF NOT EXISTS fiscal_year_id BIGINT;
        CREATE INDEX IF NOT EXISTS idx_journal_vouchers_fy_scope ON journal_vouchers (tenant_id, company_id, fiscal_year_id);
        UPDATE journal_vouchers t
        SET fiscal_year_id = COALESCE(
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                  AND cfy.start_date_ad IS NOT NULL
                  AND cfy.end_date_ad IS NOT NULL
                  AND (voucher_date) >= cfy.start_date_ad
                  AND (voucher_date) <= cfy.end_date_ad
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            ),
            (
                SELECT cfy.id
                FROM company_fiscal_years cfy
                WHERE cfy.tenant_id = t.tenant_id
                  AND cfy.company_id = t.company_id
                ORDER BY cfy.is_active DESC, cfy.is_locked ASC, cfy.start_date_ad DESC, cfy.id DESC
                LIMIT 1
            )
        )
        WHERE t.fiscal_year_id IS NULL;

        IF NOT EXISTS (
            SELECT 1 FROM pg_constraint
            WHERE conname = 'fk_journal_vouchers_fiscal_year'
              AND conrelid = 'public.journal_vouchers'::regclass
        ) THEN
            ALTER TABLE journal_vouchers
                ADD CONSTRAINT fk_journal_vouchers_fiscal_year
                FOREIGN KEY (fiscal_year_id) REFERENCES company_fiscal_years(id) NOT VALID;
        END IF;
        BEGIN
            ALTER TABLE journal_vouchers VALIDATE CONSTRAINT fk_journal_vouchers_fiscal_year;
        EXCEPTION WHEN others THEN
            NULL;
        END;
    END IF;
END $$;

-- ---------------------------------------------------------------------------
-- Sequence Tables: add branch_id scoping & widen period_key to VARCHAR(64)
-- ---------------------------------------------------------------------------
DO $$
BEGIN
    IF to_regclass('public.document_sequences') IS NOT NULL THEN
        ALTER TABLE document_sequences ADD COLUMN IF NOT EXISTS branch_id BIGINT NOT NULL DEFAULT 0;
        UPDATE document_sequences SET branch_id = 0 WHERE branch_id IS NULL;
        BEGIN
            ALTER TABLE document_sequences ALTER COLUMN period_key TYPE VARCHAR(64);
        EXCEPTION WHEN others THEN
            NULL;
        END;
        IF EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_document_sequences_scope' AND conrelid = 'public.document_sequences'::regclass) THEN
            ALTER TABLE document_sequences DROP CONSTRAINT uk_document_sequences_scope;
        END IF;
        IF EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = 'public' AND tablename = 'document_sequences' AND indexname = 'uk_document_sequences_scope') THEN
            DROP INDEX IF EXISTS uk_document_sequences_scope;
        END IF;
        ALTER TABLE document_sequences ADD CONSTRAINT uk_document_sequences_scope UNIQUE (tenant_id, company_id, branch_id, document_type, period_key);
    END IF;
END $$;

DO $$
BEGIN
    IF to_regclass('public.pos_document_sequences') IS NOT NULL THEN
        ALTER TABLE pos_document_sequences ADD COLUMN IF NOT EXISTS branch_id BIGINT NOT NULL DEFAULT 0;
        UPDATE pos_document_sequences SET branch_id = 0 WHERE branch_id IS NULL;
        BEGIN
            ALTER TABLE pos_document_sequences ALTER COLUMN period_key TYPE VARCHAR(64);
        EXCEPTION WHEN others THEN
            NULL;
        END;
        IF EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_pos_document_sequences_scope' AND conrelid = 'public.pos_document_sequences'::regclass) THEN
            ALTER TABLE pos_document_sequences DROP CONSTRAINT uk_pos_document_sequences_scope;
        END IF;
        IF EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = 'public' AND tablename = 'pos_document_sequences' AND indexname = 'uk_pos_document_sequences_scope') THEN
            DROP INDEX IF EXISTS uk_pos_document_sequences_scope;
        END IF;
        ALTER TABLE pos_document_sequences ADD CONSTRAINT uk_pos_document_sequences_scope UNIQUE (tenant_id, company_id, branch_id, document_type, period_key);
    END IF;
END $$;

DO $$
BEGIN
    IF to_regclass('public.sales_document_sequences') IS NOT NULL THEN
        ALTER TABLE sales_document_sequences ADD COLUMN IF NOT EXISTS branch_id BIGINT NOT NULL DEFAULT 0;
        UPDATE sales_document_sequences SET branch_id = 0 WHERE branch_id IS NULL;
        BEGIN
            ALTER TABLE sales_document_sequences ALTER COLUMN period_key TYPE VARCHAR(64);
        EXCEPTION WHEN others THEN
            NULL;
        END;
        IF EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_sales_document_sequences_scope' AND conrelid = 'public.sales_document_sequences'::regclass) THEN
            ALTER TABLE sales_document_sequences DROP CONSTRAINT uk_sales_document_sequences_scope;
        END IF;
        IF EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = 'public' AND tablename = 'sales_document_sequences' AND indexname = 'uk_sales_document_sequences_scope') THEN
            DROP INDEX IF EXISTS uk_sales_document_sequences_scope;
        END IF;
        ALTER TABLE sales_document_sequences ADD CONSTRAINT uk_sales_document_sequences_scope UNIQUE (tenant_id, company_id, branch_id, document_type, period_key);
    END IF;
END $$;

DO $$
BEGIN
    IF to_regclass('public.procurement_document_sequences') IS NOT NULL THEN
        ALTER TABLE procurement_document_sequences ADD COLUMN IF NOT EXISTS branch_id BIGINT NOT NULL DEFAULT 0;
        UPDATE procurement_document_sequences SET branch_id = 0 WHERE branch_id IS NULL;
        BEGIN
            ALTER TABLE procurement_document_sequences ALTER COLUMN period_key TYPE VARCHAR(64);
        EXCEPTION WHEN others THEN
            NULL;
        END;
        IF EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_procurement_document_sequences_scope' AND conrelid = 'public.procurement_document_sequences'::regclass) THEN
            ALTER TABLE procurement_document_sequences DROP CONSTRAINT uk_procurement_document_sequences_scope;
        END IF;
        IF EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = 'public' AND tablename = 'procurement_document_sequences' AND indexname = 'uk_procurement_document_sequences_scope') THEN
            DROP INDEX IF EXISTS uk_procurement_document_sequences_scope;
        END IF;
        IF EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_document_sequences_scope' AND conrelid = 'public.procurement_document_sequences'::regclass) THEN
            ALTER TABLE procurement_document_sequences DROP CONSTRAINT uk_document_sequences_scope;
        END IF;
        IF EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = 'public' AND tablename = 'procurement_document_sequences' AND indexname = 'uk_document_sequences_scope') THEN
            DROP INDEX IF EXISTS uk_document_sequences_scope;
        END IF;
        ALTER TABLE procurement_document_sequences ADD CONSTRAINT uk_procurement_document_sequences_scope UNIQUE (tenant_id, company_id, branch_id, document_type, period_key);
    END IF;
END $$;

DO $$
BEGIN
    IF to_regclass('public.fiscal_bill_sequences') IS NOT NULL THEN
        ALTER TABLE fiscal_bill_sequences ADD COLUMN IF NOT EXISTS branch_id BIGINT NOT NULL DEFAULT 0;
        UPDATE fiscal_bill_sequences SET branch_id = 0 WHERE branch_id IS NULL;
        IF EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_fiscal_bill_sequences_scope' AND conrelid = 'public.fiscal_bill_sequences'::regclass) THEN
            ALTER TABLE fiscal_bill_sequences DROP CONSTRAINT uk_fiscal_bill_sequences_scope;
        END IF;
        IF EXISTS (SELECT 1 FROM pg_indexes WHERE schemaname = 'public' AND tablename = 'fiscal_bill_sequences' AND indexname = 'uk_fiscal_bill_sequences_scope') THEN
            DROP INDEX IF EXISTS uk_fiscal_bill_sequences_scope;
        END IF;
        ALTER TABLE fiscal_bill_sequences ADD CONSTRAINT uk_fiscal_bill_sequences_scope UNIQUE (tenant_id, company_id, branch_id, fiscal_year_id, document_type);
    END IF;
END $$;
