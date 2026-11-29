-- Migration: V070__add_tds_payable_account_to_finance_configs.sql
-- Description: Add default_tds_payable_account_id to company_finance_configs for Withholding Tax (TDS) GL liability mapping under Nepal Income Tax Act 2058.

ALTER TABLE company_finance_configs
    ADD COLUMN IF NOT EXISTS default_tds_payable_account_id BIGINT REFERENCES accounts(id) ON DELETE RESTRICT;

-- For existing configs, if an account with code '2050' (Withholding Tax / TDS Payable) exists for that company, set it as default
UPDATE company_finance_configs cfc
SET default_tds_payable_account_id = a.id
FROM accounts a
WHERE cfc.default_tds_payable_account_id IS NULL
  AND a.tenant_id = cfc.tenant_id
  AND a.company_id = cfc.company_id
  AND a.code = '2050';

