-- V123__create_hr_payroll_schema.sql
-- Configurable HR & Payroll module (business:hr): employees, branch-aware payroll configs,
-- earning/deduction components, salary structures, fiscal-year tax slabs, monthly attendance,
-- salary advances / EMI loans, and payroll calculation / disbursement runs.

-- 1. Payroll Components (Configurable Earnings & Deductions)
CREATE TABLE IF NOT EXISTS public.payroll_components (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL REFERENCES public.companies(id) ON DELETE RESTRICT,
    code VARCHAR(40) NOT NULL,
    name VARCHAR(150) NOT NULL,
    component_type VARCHAR(20) NOT NULL CHECK (component_type IN ('EARNING', 'DEDUCTION')),
    calculation_type VARCHAR(30) NOT NULL CHECK (calculation_type IN ('FIXED', 'PERCENT_OF_BASIC', 'PERCENT_OF_GROSS')),
    default_value NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    is_taxable BOOLEAN NOT NULL DEFAULT TRUE,
    is_ssf_base BOOLEAN NOT NULL DEFAULT FALSE,
    show_on_payslip BOOLEAN NOT NULL DEFAULT TRUE,
    gl_account_id BIGINT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255) NOT NULL DEFAULT 'system',
    updated_by VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_payroll_components_company_code UNIQUE (company_id, code)
);

CREATE INDEX IF NOT EXISTS idx_payroll_components_scope_active
    ON public.payroll_components (tenant_id, company_id, is_active);

-- 2. Salary Structures & Lines
CREATE TABLE IF NOT EXISTS public.salary_structures (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL REFERENCES public.companies(id) ON DELETE RESTRICT,
    code VARCHAR(40) NOT NULL,
    name VARCHAR(150) NOT NULL,
    description VARCHAR(500),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255) NOT NULL DEFAULT 'system',
    updated_by VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_salary_structures_company_code UNIQUE (company_id, code)
);

CREATE INDEX IF NOT EXISTS idx_salary_structures_scope_active
    ON public.salary_structures (tenant_id, company_id, is_active);

CREATE TABLE IF NOT EXISTS public.salary_structure_lines (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL REFERENCES public.companies(id) ON DELETE RESTRICT,
    salary_structure_id BIGINT NOT NULL REFERENCES public.salary_structures(id) ON DELETE CASCADE,
    component_id BIGINT NOT NULL REFERENCES public.payroll_components(id) ON DELETE RESTRICT,
    override_calculation_type VARCHAR(30) NULL CHECK (override_calculation_type IN ('FIXED', 'PERCENT_OF_BASIC', 'PERCENT_OF_GROSS')),
    override_value NUMERIC(19, 4) NULL,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255) NOT NULL DEFAULT 'system',
    updated_by VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_salary_structure_lines_component UNIQUE (salary_structure_id, component_id)
);

CREATE INDEX IF NOT EXISTS idx_salary_structure_lines_scope
    ON public.salary_structure_lines (tenant_id, company_id, salary_structure_id);

-- 3. HR Employees
CREATE TABLE IF NOT EXISTS public.hr_employees (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL REFERENCES public.companies(id) ON DELETE RESTRICT,
    branch_id BIGINT NULL,
    user_id BIGINT NULL UNIQUE,
    employee_code VARCHAR(40) NOT NULL,
    full_name VARCHAR(200) NOT NULL,
    pan_no VARCHAR(30),
    ssf_no VARCHAR(40),
    epf_no VARCHAR(40),
    cit_no VARCHAR(40),
    marital_status VARCHAR(16) NOT NULL DEFAULT 'SINGLE' CHECK (marital_status IN ('SINGLE', 'MARRIED')),
    gender VARCHAR(16) NOT NULL DEFAULT 'MALE' CHECK (gender IN ('MALE', 'FEMALE', 'OTHER')),
    is_disabled BOOLEAN NOT NULL DEFAULT FALSE,
    remote_area_category VARCHAR(10) NOT NULL DEFAULT 'NONE' CHECK (remote_area_category IN ('NONE', 'A', 'B', 'C', 'D', 'E')),
    employment_type VARCHAR(20) NOT NULL DEFAULT 'FULL_TIME' CHECK (employment_type IN ('FULL_TIME', 'PART_TIME', 'CONTRACT', 'DAILY_WAGE')),
    department VARCHAR(120),
    designation VARCHAR(120),
    bank_name VARCHAR(150),
    bank_account_no VARCHAR(100),
    join_date DATE NOT NULL,
    exit_date DATE NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'ON_LEAVE', 'RESIGNED', 'TERMINATED')),
    salary_structure_id BIGINT NULL REFERENCES public.salary_structures(id) ON DELETE SET NULL,
    base_monthly_salary NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255) NOT NULL DEFAULT 'system',
    updated_by VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_hr_employees_company_code UNIQUE (company_id, employee_code)
);

CREATE INDEX IF NOT EXISTS idx_hr_employees_scope_status
    ON public.hr_employees (tenant_id, company_id, branch_id, status);

-- 4. Payroll Configs (Company Default + Optional Branch Override)
CREATE TABLE IF NOT EXISTS public.payroll_configs (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL REFERENCES public.companies(id) ON DELETE RESTRICT,
    branch_id BIGINT NULL,
    pay_cycle VARCHAR(20) NOT NULL DEFAULT 'MONTHLY' CHECK (pay_cycle IN ('MONTHLY', 'WEEKLY', 'BIWEEKLY', 'DAILY_WAGE')),
    attendance_mode VARCHAR(25) NOT NULL DEFAULT 'MANUAL_SUMMARY' CHECK (attendance_mode IN ('MANUAL_SUMMARY', 'DAILY_LOG', 'BIOMETRIC_IMPORT')),
    enable_ssf BOOLEAN NOT NULL DEFAULT TRUE,
    ssf_employee_rate NUMERIC(5, 2) NOT NULL DEFAULT 11.00,
    ssf_employer_rate NUMERIC(5, 2) NOT NULL DEFAULT 20.00,
    auto_waive_sst_for_ssf BOOLEAN NOT NULL DEFAULT TRUE,
    enable_epf BOOLEAN NOT NULL DEFAULT FALSE,
    epf_employee_rate NUMERIC(5, 2) NOT NULL DEFAULT 10.00,
    epf_employer_rate NUMERIC(5, 2) NOT NULL DEFAULT 10.00,
    enable_cit BOOLEAN NOT NULL DEFAULT FALSE,
    standard_working_days INT NOT NULL DEFAULT 26,
    overtime_multiplier NUMERIC(4, 2) NOT NULL DEFAULT 1.50,
    rounding_mode VARCHAR(20) NOT NULL DEFAULT 'NEAREST_RUPEE' CHECK (rounding_mode IN ('NEAREST_RUPEE', 'TWO_DECIMALS')),
    salary_expense_account_id BIGINT NULL,
    employer_ssf_expense_account_id BIGINT NULL,
    salary_payable_account_id BIGINT NULL,
    ssf_payable_account_id BIGINT NULL,
    tds_payable_account_id BIGINT NULL,
    epf_payable_account_id BIGINT NULL,
    cit_payable_account_id BIGINT NULL,
    advance_receivable_account_id BIGINT NULL,
    default_payment_account_id BIGINT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255) NOT NULL DEFAULT 'system',
    updated_by VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_payroll_configs_scope
    ON public.payroll_configs (tenant_id, company_id, COALESCE(branch_id, 0));

CREATE INDEX IF NOT EXISTS idx_payroll_configs_scope
    ON public.payroll_configs (tenant_id, company_id);

-- 5. Payroll Tax Slabs (System Defaults tenant_id/company_id IS NULL + Company Overrides)
CREATE TABLE IF NOT EXISTS public.payroll_tax_slabs (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NULL,
    company_id BIGINT NULL REFERENCES public.companies(id) ON DELETE RESTRICT,
    fiscal_year_id BIGINT NULL,
    fiscal_year_label VARCHAR(20) NOT NULL,
    marital_status VARCHAR(16) NOT NULL DEFAULT 'ALL' CHECK (marital_status IN ('ALL', 'SINGLE', 'MARRIED')),
    min_amount NUMERIC(19, 4) NOT NULL,
    max_amount NUMERIC(19, 4) NULL,
    tax_rate NUMERIC(5, 2) NOT NULL,
    is_sst_band BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255) NOT NULL DEFAULT 'system',
    updated_by VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_payroll_tax_slabs_lookup
    ON public.payroll_tax_slabs (tenant_id, company_id, fiscal_year_label, sort_order);

-- Seed system-default FY 2083/84 progressive tax slabs (inherited unless overridden per company)
INSERT INTO public.payroll_tax_slabs (
    tenant_id, company_id, fiscal_year_label, marital_status,
    min_amount, max_amount, tax_rate, is_sst_band, sort_order, created_by
)
SELECT NULL, NULL, v.fiscal_year_label, v.marital_status,
       v.min_amount, v.max_amount, v.tax_rate, v.is_sst_band, v.sort_order, 'system'
FROM (VALUES
    ('2083/84', 'ALL', 0.0000::NUMERIC(19,4), 1000000.0000::NUMERIC(19,4), 1.00::NUMERIC(5,2), TRUE, 1),
    ('2083/84', 'ALL', 1000000.0000::NUMERIC(19,4), 1500000.0000::NUMERIC(19,4), 10.00::NUMERIC(5,2), FALSE, 2),
    ('2083/84', 'ALL', 1500000.0000::NUMERIC(19,4), 2500000.0000::NUMERIC(19,4), 20.00::NUMERIC(5,2), FALSE, 3),
    ('2083/84', 'ALL', 2500000.0000::NUMERIC(19,4), 4000000.0000::NUMERIC(19,4), 27.00::NUMERIC(5,2), FALSE, 4),
    ('2083/84', 'ALL', 4000000.0000::NUMERIC(19,4), NULL::NUMERIC(19,4), 29.00::NUMERIC(5,2), FALSE, 5)
) AS v(fiscal_year_label, marital_status, min_amount, max_amount, tax_rate, is_sst_band, sort_order)
WHERE NOT EXISTS (
    SELECT 1 FROM public.payroll_tax_slabs s
    WHERE s.tenant_id IS NULL
      AND s.company_id IS NULL
      AND s.fiscal_year_label = v.fiscal_year_label
      AND s.marital_status = v.marital_status
      AND s.sort_order = v.sort_order
);

-- 6. HR Monthly Attendance Summaries
CREATE TABLE IF NOT EXISTS public.hr_attendance_summaries (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL REFERENCES public.companies(id) ON DELETE RESTRICT,
    branch_id BIGINT NULL,
    employee_id BIGINT NOT NULL REFERENCES public.hr_employees(id) ON DELETE RESTRICT,
    fiscal_year_id BIGINT NULL,
    bs_year INT NOT NULL,
    bs_month INT NOT NULL CHECK (bs_month BETWEEN 1 AND 12),
    present_days NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    paid_leave_days NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    unpaid_leave_days NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    overtime_hours NUMERIC(7, 2) NOT NULL DEFAULT 0.00,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255) NOT NULL DEFAULT 'system',
    updated_by VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_hr_attendance_employee_month UNIQUE (company_id, employee_id, bs_year, bs_month)
);

CREATE INDEX IF NOT EXISTS idx_hr_attendance_scope_period
    ON public.hr_attendance_summaries (tenant_id, company_id, branch_id, bs_year, bs_month);

-- 7. Payroll Runs, Run Items & Item Lines
CREATE TABLE IF NOT EXISTS public.payroll_runs (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL REFERENCES public.companies(id) ON DELETE RESTRICT,
    branch_id BIGINT NULL,
    fiscal_year_id BIGINT NULL,
    bs_year INT NOT NULL,
    bs_month INT NOT NULL CHECK (bs_month BETWEEN 1 AND 12),
    run_number VARCHAR(40) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'CALCULATED', 'APPROVED', 'DISBURSED', 'CANCELLED')),
    total_gross NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    total_deductions NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    total_employer_ssf NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    total_tds NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    total_net NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    accrual_jv_ref VARCHAR(64),
    disbursement_jv_ref VARCHAR(64),
    approved_by VARCHAR(255),
    approved_at TIMESTAMPTZ,
    disbursed_by VARCHAR(255),
    disbursed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255) NOT NULL DEFAULT 'system',
    updated_by VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_payroll_runs_scope_period_number
    ON public.payroll_runs (company_id, COALESCE(branch_id, 0), bs_year, bs_month, run_number);

CREATE INDEX IF NOT EXISTS idx_payroll_runs_scope_status
    ON public.payroll_runs (tenant_id, company_id, branch_id, bs_year, bs_month, status);

CREATE TABLE IF NOT EXISTS public.payroll_run_items (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL REFERENCES public.companies(id) ON DELETE RESTRICT,
    branch_id BIGINT NULL,
    payroll_run_id BIGINT NOT NULL REFERENCES public.payroll_runs(id) ON DELETE CASCADE,
    employee_id BIGINT NOT NULL REFERENCES public.hr_employees(id) ON DELETE RESTRICT,
    gross_pay NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    ssf_employee NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    ssf_employer NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    epf_employee NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    epf_employer NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    cit_deduction NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    taxable_annual_income NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    monthly_tds NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    monthly_sst NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    loan_deduction NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    unpaid_leave_deduction NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    overtime_pay NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    net_pay NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    payment_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (payment_status IN ('PENDING', 'ON_HOLD', 'PAID')),
    payment_method VARCHAR(30),
    paid_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255) NOT NULL DEFAULT 'system',
    updated_by VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_payroll_run_items_run_employee UNIQUE (payroll_run_id, employee_id)
);

CREATE INDEX IF NOT EXISTS idx_payroll_run_items_scope
    ON public.payroll_run_items (tenant_id, company_id, payroll_run_id, employee_id);

CREATE TABLE IF NOT EXISTS public.payroll_run_item_lines (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL REFERENCES public.companies(id) ON DELETE RESTRICT,
    payroll_run_item_id BIGINT NOT NULL REFERENCES public.payroll_run_items(id) ON DELETE CASCADE,
    component_code VARCHAR(40) NOT NULL,
    component_name VARCHAR(150) NOT NULL,
    component_type VARCHAR(20) NOT NULL CHECK (component_type IN ('EARNING', 'DEDUCTION')),
    amount NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255) NOT NULL DEFAULT 'system',
    updated_by VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_payroll_run_item_lines_item
    ON public.payroll_run_item_lines (tenant_id, company_id, payroll_run_item_id);

-- 8. Payroll Loans & Salary Advances + Installments
CREATE TABLE IF NOT EXISTS public.payroll_loans (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL REFERENCES public.companies(id) ON DELETE RESTRICT,
    branch_id BIGINT NULL,
    employee_id BIGINT NOT NULL REFERENCES public.hr_employees(id) ON DELETE RESTRICT,
    loan_type VARCHAR(20) NOT NULL CHECK (loan_type IN ('ADVANCE', 'LOAN')),
    principal_amount NUMERIC(19, 4) NOT NULL,
    interest_rate NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    installment_count INT NOT NULL CHECK (installment_count >= 1),
    monthly_emi NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    outstanding_balance NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    disbursed_date DATE NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'REQUESTED' CHECK (status IN ('REQUESTED', 'APPROVED', 'DISBURSED', 'CLOSED', 'CANCELLED')),
    source_reference VARCHAR(100),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255) NOT NULL DEFAULT 'system',
    updated_by VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_payroll_loans_scope_employee
    ON public.payroll_loans (tenant_id, company_id, branch_id, employee_id, status);

CREATE TABLE IF NOT EXISTS public.payroll_loan_installments (
    id BIGSERIAL PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL REFERENCES public.companies(id) ON DELETE RESTRICT,
    loan_id BIGINT NOT NULL REFERENCES public.payroll_loans(id) ON DELETE CASCADE,
    installment_no INT NOT NULL,
    due_bs_year INT NOT NULL,
    due_bs_month INT NOT NULL CHECK (due_bs_month BETWEEN 1 AND 12),
    principal_part NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    interest_part NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    total_emi NUMERIC(19, 4) NOT NULL DEFAULT 0.0000,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'DEDUCTED', 'SKIPPED', 'PAID_DIRECT')),
    payroll_run_item_id BIGINT NULL REFERENCES public.payroll_run_items(id) ON DELETE SET NULL,
    skip_reason VARCHAR(255) NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by VARCHAR(255) NOT NULL DEFAULT 'system',
    updated_by VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_payroll_loan_installment_no UNIQUE (loan_id, installment_no)
);

CREATE INDEX IF NOT EXISTS idx_payroll_loan_installments_due
    ON public.payroll_loan_installments (tenant_id, company_id, due_bs_year, due_bs_month, status);
