-- ============================================================================
-- V063: Add enabled_modules to companies for modular composable ERP packaging
-- Supports standalone Accounting ("FINANCE") vs Full ERP ("FINANCE,SALES,PROCUREMENT,POS,INVENTORY")
-- ============================================================================

ALTER TABLE companies 
    ADD COLUMN IF NOT EXISTS enabled_modules TEXT NOT NULL DEFAULT 'FINANCE,SALES,PROCUREMENT,POS,INVENTORY,REPORTS';

