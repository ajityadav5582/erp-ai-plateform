-- V087: Ensure each company has at most one active fiscal year when legacy seed
-- data left multiple fiscal years active for the same company. Keeps the newest
-- active fiscal year (latest start_date, then highest id) active and deactivates
-- older duplicate active rows.
UPDATE company_fiscal_years cfy
SET is_active = false
WHERE cfy.is_active = true
  AND EXISTS (
      SELECT 1
      FROM company_fiscal_years newer
      WHERE newer.tenant_id = cfy.tenant_id
        AND newer.company_id = cfy.company_id
        AND newer.is_active = true
        AND (
            newer.start_date > cfy.start_date
            OR (newer.start_date = cfy.start_date AND newer.id > cfy.id)
        )
  );
