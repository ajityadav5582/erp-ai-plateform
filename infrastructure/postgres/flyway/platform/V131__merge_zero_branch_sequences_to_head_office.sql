-- ============================================================================
-- V131__merge_zero_branch_sequences_to_head_office.sql
--
-- Chunk 2 of Unified Branch Architecture:
-- Safely merge any legacy/coerced branch_id = 0 document sequence rows into
-- each company's Head Office (HO) branch row using GREATEST(current_value)
-- while preserving timestamps, and delete the merged branch_id = 0 rows.
--
-- Explicitly excludes global sequence rows in document_sequences
-- (e.g. document_type = 'LOAN_PAYMENT' or period_key = 'ALL').
-- Does NOT drop branch_id from any uk_*_scope unique constraint.
-- ============================================================================

-- 1. sales_document_sequences
DO $$
BEGIN
    IF to_regclass('public.sales_document_sequences') IS NOT NULL
       AND to_regclass('public.branches') IS NOT NULL THEN
        WITH ho_targets AS (
            SELECT DISTINCT ON (s.tenant_id, s.company_id)
                s.tenant_id,
                s.company_id,
                b.id AS ho_branch_id
            FROM sales_document_sequences s
            JOIN branches b
              ON b.tenant_id = s.tenant_id
             AND b.company_id = s.company_id
             AND (b.is_head_office = TRUE OR UPPER(TRIM(b.branch_code)) = 'HO')
            WHERE s.branch_id = 0
            ORDER BY s.tenant_id, s.company_id, b.is_head_office DESC, b.id ASC
        ),
        zero_rows AS (
            SELECT
                s.id,
                s.tenant_id,
                s.company_id,
                h.ho_branch_id,
                s.document_type,
                s.period_key,
                s.current_value,
                s.last_allocated_at
            FROM sales_document_sequences s
            JOIN ho_targets h
              ON h.tenant_id = s.tenant_id
             AND h.company_id = s.company_id
            WHERE s.branch_id = 0
        ),
        upserted AS (
            INSERT INTO sales_document_sequences (
                tenant_id, company_id, branch_id, document_type, period_key,
                current_value, last_allocated_at
            )
            SELECT
                z.tenant_id, z.company_id, z.ho_branch_id, z.document_type, z.period_key,
                z.current_value, z.last_allocated_at
            FROM zero_rows z
            ON CONFLICT (tenant_id, company_id, branch_id, document_type, period_key)
            DO UPDATE SET
                current_value = GREATEST(sales_document_sequences.current_value, EXCLUDED.current_value),
                last_allocated_at = GREATEST(sales_document_sequences.last_allocated_at, EXCLUDED.last_allocated_at)
            RETURNING tenant_id, company_id, document_type, period_key
        )
        DELETE FROM sales_document_sequences s
        USING zero_rows z
        WHERE s.id = z.id
          AND s.branch_id = 0
          AND EXISTS (SELECT 1 FROM upserted);
    END IF;
END $$;

-- 2. pos_document_sequences
DO $$
BEGIN
    IF to_regclass('public.pos_document_sequences') IS NOT NULL
       AND to_regclass('public.branches') IS NOT NULL THEN
        WITH ho_targets AS (
            SELECT DISTINCT ON (s.tenant_id, s.company_id)
                s.tenant_id,
                s.company_id,
                b.id AS ho_branch_id
            FROM pos_document_sequences s
            JOIN branches b
              ON b.tenant_id = s.tenant_id
             AND b.company_id = s.company_id
             AND (b.is_head_office = TRUE OR UPPER(TRIM(b.branch_code)) = 'HO')
            WHERE s.branch_id = 0
            ORDER BY s.tenant_id, s.company_id, b.is_head_office DESC, b.id ASC
        ),
        zero_rows AS (
            SELECT
                s.id,
                s.tenant_id,
                s.company_id,
                h.ho_branch_id,
                s.document_type,
                s.period_key,
                s.current_value,
                s.last_allocated_at,
                s.created_at,
                s.updated_at,
                s.created_by,
                s.updated_by,
                s.version
            FROM pos_document_sequences s
            JOIN ho_targets h
              ON h.tenant_id = s.tenant_id
             AND h.company_id = s.company_id
            WHERE s.branch_id = 0
        ),
        upserted AS (
            INSERT INTO pos_document_sequences (
                tenant_id, company_id, branch_id, document_type, period_key,
                current_value, last_allocated_at, created_at, updated_at, created_by, updated_by, version
            )
            SELECT
                z.tenant_id, z.company_id, z.ho_branch_id, z.document_type, z.period_key,
                z.current_value, z.last_allocated_at,
                COALESCE(z.created_at, CURRENT_TIMESTAMP), z.updated_at, z.created_by, z.updated_by, COALESCE(z.version, 0)
            FROM zero_rows z
            ON CONFLICT (tenant_id, company_id, branch_id, document_type, period_key)
            DO UPDATE SET
                current_value = GREATEST(pos_document_sequences.current_value, EXCLUDED.current_value),
                last_allocated_at = GREATEST(pos_document_sequences.last_allocated_at, EXCLUDED.last_allocated_at),
                updated_at = GREATEST(pos_document_sequences.updated_at, EXCLUDED.updated_at)
            RETURNING tenant_id, company_id, document_type, period_key
        )
        DELETE FROM pos_document_sequences s
        USING zero_rows z
        WHERE s.id = z.id
          AND s.branch_id = 0
          AND EXISTS (SELECT 1 FROM upserted);
    END IF;
END $$;

-- 3. procurement_document_sequences
DO $$
BEGIN
    IF to_regclass('public.procurement_document_sequences') IS NOT NULL
       AND to_regclass('public.branches') IS NOT NULL THEN
        WITH ho_targets AS (
            SELECT DISTINCT ON (s.tenant_id, s.company_id)
                s.tenant_id,
                s.company_id,
                b.id AS ho_branch_id
            FROM procurement_document_sequences s
            JOIN branches b
              ON b.tenant_id = s.tenant_id
             AND b.company_id = s.company_id
             AND (b.is_head_office = TRUE OR UPPER(TRIM(b.branch_code)) = 'HO')
            WHERE s.branch_id = 0
            ORDER BY s.tenant_id, s.company_id, b.is_head_office DESC, b.id ASC
        ),
        zero_rows AS (
            SELECT
                s.id,
                s.tenant_id,
                s.company_id,
                h.ho_branch_id,
                s.document_type,
                s.period_key,
                s.current_value,
                s.last_allocated_at,
                s.created_at,
                s.updated_at,
                s.created_by,
                s.updated_by,
                s.version
            FROM procurement_document_sequences s
            JOIN ho_targets h
              ON h.tenant_id = s.tenant_id
             AND h.company_id = s.company_id
            WHERE s.branch_id = 0
        ),
        upserted AS (
            INSERT INTO procurement_document_sequences (
                tenant_id, company_id, branch_id, document_type, period_key,
                current_value, last_allocated_at, created_at, updated_at, created_by, updated_by, version
            )
            SELECT
                z.tenant_id, z.company_id, z.ho_branch_id, z.document_type, z.period_key,
                z.current_value, z.last_allocated_at,
                COALESCE(z.created_at, CURRENT_TIMESTAMP), z.updated_at, z.created_by, z.updated_by, COALESCE(z.version, 0)
            FROM zero_rows z
            ON CONFLICT (tenant_id, company_id, branch_id, document_type, period_key)
            DO UPDATE SET
                current_value = GREATEST(procurement_document_sequences.current_value, EXCLUDED.current_value),
                last_allocated_at = GREATEST(procurement_document_sequences.last_allocated_at, EXCLUDED.last_allocated_at),
                updated_at = GREATEST(procurement_document_sequences.updated_at, EXCLUDED.updated_at)
            RETURNING tenant_id, company_id, document_type, period_key
        )
        DELETE FROM procurement_document_sequences s
        USING zero_rows z
        WHERE s.id = z.id
          AND s.branch_id = 0
          AND EXISTS (SELECT 1 FROM upserted);
    END IF;
END $$;

-- 4. fiscal_bill_sequences
DO $$
BEGIN
    IF to_regclass('public.fiscal_bill_sequences') IS NOT NULL
       AND to_regclass('public.branches') IS NOT NULL THEN
        WITH ho_targets AS (
            SELECT DISTINCT ON (s.tenant_id, s.company_id)
                s.tenant_id,
                s.company_id,
                b.id AS ho_branch_id
            FROM fiscal_bill_sequences s
            JOIN branches b
              ON b.tenant_id = s.tenant_id
             AND b.company_id = s.company_id
             AND (b.is_head_office = TRUE OR UPPER(TRIM(b.branch_code)) = 'HO')
            WHERE s.branch_id = 0
            ORDER BY s.tenant_id, s.company_id, b.is_head_office DESC, b.id ASC
        ),
        zero_rows AS (
            SELECT
                s.id,
                s.tenant_id,
                s.company_id,
                h.ho_branch_id,
                s.fiscal_year_id,
                s.document_type,
                s.prefix,
                s.current_value,
                s.last_allocated_at,
                s.created_at,
                s.updated_at,
                s.created_by,
                s.updated_by,
                s.version
            FROM fiscal_bill_sequences s
            JOIN ho_targets h
              ON h.tenant_id = s.tenant_id
             AND h.company_id = s.company_id
            WHERE s.branch_id = 0
        ),
        upserted AS (
            INSERT INTO fiscal_bill_sequences (
                tenant_id, company_id, branch_id, fiscal_year_id, document_type,
                prefix, current_value, last_allocated_at, created_at, updated_at, created_by, updated_by, version
            )
            SELECT
                z.tenant_id, z.company_id, z.ho_branch_id, z.fiscal_year_id, z.document_type,
                z.prefix, z.current_value, z.last_allocated_at,
                COALESCE(z.created_at, CURRENT_TIMESTAMP), z.updated_at, z.created_by, z.updated_by, COALESCE(z.version, 0)
            FROM zero_rows z
            ON CONFLICT (tenant_id, company_id, branch_id, fiscal_year_id, document_type)
            DO UPDATE SET
                current_value = GREATEST(fiscal_bill_sequences.current_value, EXCLUDED.current_value),
                last_allocated_at = GREATEST(fiscal_bill_sequences.last_allocated_at, EXCLUDED.last_allocated_at),
                updated_at = GREATEST(fiscal_bill_sequences.updated_at, EXCLUDED.updated_at)
            RETURNING tenant_id, company_id, fiscal_year_id, document_type
        )
        DELETE FROM fiscal_bill_sequences s
        USING zero_rows z
        WHERE s.id = z.id
          AND s.branch_id = 0
          AND EXISTS (SELECT 1 FROM upserted);
    END IF;
END $$;

-- 5. document_sequences (shared; explicitly excludes global sequences such as LOAN_PAYMENT / ALL)
DO $$
BEGIN
    IF to_regclass('public.document_sequences') IS NOT NULL
       AND to_regclass('public.branches') IS NOT NULL THEN
        WITH ho_targets AS (
            SELECT DISTINCT ON (s.tenant_id, s.company_id)
                s.tenant_id,
                s.company_id,
                b.id AS ho_branch_id
            FROM document_sequences s
            JOIN branches b
              ON b.tenant_id = s.tenant_id
             AND b.company_id = s.company_id
             AND (b.is_head_office = TRUE OR UPPER(TRIM(b.branch_code)) = 'HO')
            WHERE s.branch_id = 0
              AND s.document_type <> 'LOAN_PAYMENT'
              AND s.period_key <> 'ALL'
            ORDER BY s.tenant_id, s.company_id, b.is_head_office DESC, b.id ASC
        ),
        zero_rows AS (
            SELECT
                s.id,
                s.tenant_id,
                s.company_id,
                h.ho_branch_id,
                s.document_type,
                s.period_key,
                s.current_value,
                s.last_allocated_at
            FROM document_sequences s
            JOIN ho_targets h
              ON h.tenant_id = s.tenant_id
             AND h.company_id = s.company_id
            WHERE s.branch_id = 0
              AND s.document_type <> 'LOAN_PAYMENT'
              AND s.period_key <> 'ALL'
        ),
        upserted AS (
            INSERT INTO document_sequences (
                tenant_id, company_id, branch_id, document_type, period_key,
                current_value, last_allocated_at
            )
            SELECT
                z.tenant_id, z.company_id, z.ho_branch_id, z.document_type, z.period_key,
                z.current_value, z.last_allocated_at
            FROM zero_rows z
            ON CONFLICT (tenant_id, company_id, branch_id, document_type, period_key)
            DO UPDATE SET
                current_value = GREATEST(document_sequences.current_value, EXCLUDED.current_value),
                last_allocated_at = GREATEST(document_sequences.last_allocated_at, EXCLUDED.last_allocated_at)
            RETURNING tenant_id, company_id, document_type, period_key
        )
        DELETE FROM document_sequences s
        USING zero_rows z
        WHERE s.id = z.id
          AND s.branch_id = 0
          AND s.document_type <> 'LOAN_PAYMENT'
          AND s.period_key <> 'ALL'
          AND EXISTS (SELECT 1 FROM upserted);
    END IF;
END $$;
