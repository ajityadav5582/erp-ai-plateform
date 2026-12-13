-- Migration: V68
-- Description: Restore database-level uniqueness for branch code and name within a company.
--
-- V44 introduced company-scoped unique indexes on (company_id, branch_code) and
-- (company_id, branch_name); V49 dropped them and they were never recreated, so
-- uniqueness is currently enforced only at the service layer. This migration
-- restores the two non-partial unique indexes so ACTIVE and INACTIVE branches
-- both reserve their identifiers.
--
-- Scope:
--   * Branch code is unique within a company: (company_id, branch_code)
--   * Branch name is unique within a company: (company_id, branch_name)
--   * The same code/name across different companies remains allowed.
--   * Branches without a company (company_id IS NULL) are not constrained, matching
--     the unique-index semantics (NULLs are distinct in PostgreSQL).
--
-- The migration aborts without modifying any data if duplicates already exist.

-- ============================================================
-- 1. Detect duplicate (company_id, branch_code) groups
-- ============================================================
DO $$
DECLARE
    dup RECORD;
BEGIN
    FOR dup IN
        SELECT company_id, branch_code, count(*) AS row_count
        FROM branches
        WHERE company_id IS NOT NULL
        GROUP BY company_id, branch_code
        HAVING count(*) > 1
        ORDER BY company_id, branch_code
    LOOP
        RAISE EXCEPTION
            'Duplicate branch_code "%" in company % (rows: %). Resolve duplicates before restoring branch code uniqueness.',
            dup.branch_code, dup.company_id, dup.row_count;
    END LOOP;
END $$;

-- ============================================================
-- 2. Detect duplicate (company_id, branch_name) groups
-- ============================================================
DO $$
DECLARE
    dup RECORD;
BEGIN
    FOR dup IN
        SELECT company_id, branch_name, count(*) AS row_count
        FROM branches
        WHERE company_id IS NOT NULL
        GROUP BY company_id, branch_name
        HAVING count(*) > 1
        ORDER BY company_id, branch_name
    LOOP
        RAISE EXCEPTION
            'Duplicate branch_name "%" in company % (rows: %). Resolve duplicates before restoring branch name uniqueness.',
            dup.branch_name, dup.company_id, dup.row_count;
    END LOOP;
END $$;

-- ============================================================
-- 3. Create the company-scoped unique indexes (non-partial)
-- ============================================================
CREATE UNIQUE INDEX IF NOT EXISTS uk_branches_company_branch_code
    ON branches(company_id, branch_code);

CREATE UNIQUE INDEX IF NOT EXISTS uk_branches_company_branch_name
    ON branches(company_id, branch_name);