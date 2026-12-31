-- ============================================================================
-- V128: Configurable Nepali Bank Cheque Print Templates & PDC Print Metadata
-- ============================================================================

CREATE TABLE IF NOT EXISTS cheque_print_templates (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    bank_name VARCHAR(150) NOT NULL,
    template_name VARCHAR(150) NOT NULL,
    page_width_mm NUMERIC(6,2) NOT NULL DEFAULT 203.00,
    page_height_mm NUMERIC(6,2) NOT NULL DEFAULT 92.00,
    date_format VARCHAR(20) NOT NULL DEFAULT 'DDMMYYYY'
        CHECK (date_format IN ('DDMMYYYY', 'BS', 'AD', 'DUAL')),
    date_x_mm NUMERIC(6,2) NOT NULL DEFAULT 150.00,
    date_y_mm NUMERIC(6,2) NOT NULL DEFAULT 12.00,
    payee_x_mm NUMERIC(6,2) NOT NULL DEFAULT 24.00,
    payee_y_mm NUMERIC(6,2) NOT NULL DEFAULT 27.00,
    payee_width_mm NUMERIC(6,2) NOT NULL DEFAULT 130.00,
    amount_words_line1_x_mm NUMERIC(6,2) NOT NULL DEFAULT 32.00,
    amount_words_line1_y_mm NUMERIC(6,2) NOT NULL DEFAULT 36.00,
    amount_words_line1_width_mm NUMERIC(6,2) NOT NULL DEFAULT 115.00,
    amount_words_line2_x_mm NUMERIC(6,2) NOT NULL DEFAULT 18.00,
    amount_words_line2_y_mm NUMERIC(6,2) NOT NULL DEFAULT 44.00,
    amount_figures_x_mm NUMERIC(6,2) NOT NULL DEFAULT 156.00,
    amount_figures_y_mm NUMERIC(6,2) NOT NULL DEFAULT 41.00,
    ac_payee_x_mm NUMERIC(6,2) NOT NULL DEFAULT 16.00,
    ac_payee_y_mm NUMERIC(6,2) NOT NULL DEFAULT 12.00,
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    created_by VARCHAR(100),
    updated_by VARCHAR(100),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_cheque_print_template_name UNIQUE (tenant_id, company_id, template_name)
);

CREATE INDEX IF NOT EXISTS idx_cheque_print_templates_scope
    ON cheque_print_templates (tenant_id, company_id, is_default, is_active);

-- Extend pdc_cheques with cheque printing metadata
ALTER TABLE pdc_cheques
    ADD COLUMN IF NOT EXISTS cheque_printed_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS cheque_printed_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS payee_name VARCHAR(200),
    ADD COLUMN IF NOT EXISTS ac_payee_only BOOLEAN NOT NULL DEFAULT TRUE;

-- Seed 7 major Nepali bank presets for all existing finance-configured companies
WITH presets AS (
    SELECT * FROM (VALUES
        ('Nabil Bank', 'Nabil Bank Standard (CTS-2010)', 203.00, 92.00, 'DDMMYYYY', 151.00, 11.50, 25.00, 27.00, 128.00, 34.00, 36.00, 112.00, 18.00, 44.00, 155.00, 41.00, 15.00, 11.00, TRUE),
        ('NIC Asia Bank', 'NIC Asia Standard (CTS-2010)', 203.00, 92.00, 'DDMMYYYY', 150.00, 12.00, 24.00, 26.50, 128.00, 33.00, 35.50, 114.00, 18.00, 43.50, 156.00, 40.50, 15.00, 11.00, FALSE),
        ('Global IME Bank', 'Global IME Standard (CTS-2010)', 203.00, 92.00, 'DDMMYYYY', 152.00, 11.00, 24.00, 27.50, 126.00, 34.00, 36.50, 112.00, 18.00, 44.50, 155.00, 41.50, 16.00, 11.00, FALSE),
        ('Nepal Investment Mega Bank (NIMB)', 'NIMB Standard (CTS-2010)', 203.00, 92.00, 'DDMMYYYY', 149.00, 12.00, 25.00, 27.00, 128.00, 35.00, 36.00, 112.00, 18.00, 44.00, 154.00, 41.00, 15.00, 11.00, FALSE),
        ('Siddhartha Bank', 'Siddhartha Bank Standard (CTS-2010)', 203.00, 92.00, 'DDMMYYYY', 151.00, 11.50, 24.00, 26.50, 128.00, 33.00, 35.50, 112.00, 18.00, 43.50, 156.00, 40.50, 15.00, 11.00, FALSE),
        ('Everest Bank', 'Everest Bank Standard (CTS-2010)', 203.00, 92.00, 'DDMMYYYY', 150.00, 12.50, 24.00, 28.00, 126.00, 34.00, 37.00, 110.00, 18.00, 45.00, 155.00, 42.00, 16.00, 12.00, FALSE),
        ('Rastriya Banijya Bank (RBB)', 'Rastriya Banijya Bank (CTS-2010)', 203.00, 92.00, 'BS', 146.00, 12.00, 26.00, 27.50, 125.00, 35.00, 36.50, 110.00, 18.00, 44.50, 154.00, 41.50, 15.00, 11.00, FALSE)
    ) AS t(
        bank_name, template_name, page_width_mm, page_height_mm, date_format,
        date_x_mm, date_y_mm, payee_x_mm, payee_y_mm, payee_width_mm,
        amount_words_line1_x_mm, amount_words_line1_y_mm, amount_words_line1_width_mm,
        amount_words_line2_x_mm, amount_words_line2_y_mm, amount_figures_x_mm, amount_figures_y_mm,
        ac_payee_x_mm, ac_payee_y_mm, is_default
    )
)
INSERT INTO cheque_print_templates (
    tenant_id, company_id, bank_name, template_name, page_width_mm, page_height_mm,
    date_format, date_x_mm, date_y_mm, payee_x_mm, payee_y_mm, payee_width_mm,
    amount_words_line1_x_mm, amount_words_line1_y_mm, amount_words_line1_width_mm,
    amount_words_line2_x_mm, amount_words_line2_y_mm, amount_figures_x_mm, amount_figures_y_mm,
    ac_payee_x_mm, ac_payee_y_mm, is_default, is_active, created_by
)
SELECT
    cfg.tenant_id, cfg.company_id, p.bank_name, p.template_name, p.page_width_mm, p.page_height_mm,
    p.date_format, p.date_x_mm, p.date_y_mm, p.payee_x_mm, p.payee_y_mm, p.payee_width_mm,
    p.amount_words_line1_x_mm, p.amount_words_line1_y_mm, p.amount_words_line1_width_mm,
    p.amount_words_line2_x_mm, p.amount_words_line2_y_mm, p.amount_figures_x_mm, p.amount_figures_y_mm,
    p.ac_payee_x_mm, p.ac_payee_y_mm, p.is_default, TRUE, 'system'
FROM company_finance_configs cfg
CROSS JOIN presets p
ON CONFLICT (tenant_id, company_id, template_name) DO NOTHING;
