-- V126__seed_hr_permissions_and_enable_hr_module.sql
--Note: V124 and V125 were committed as empty (0-byte) files on staging, so leave them
--      untouched to preserve Flyway checksum history and apply the full idempotent
--      HR module + permission grant changes cleanly here in V126.
--
-- 1. Ensures companies have the HR module enabled by default (and backfills existing rows).
-- 2. Ensures DISBURSE action and HR resources/permissions exist in public.permissions.
-- 3. Backfills active public.role_permissions (respecting V37 tenant_id and V48 data_scope triggers).

-- ============================================================
-- 1. Enable HR module on companies
-- ============================================================
ALTER TABLE public.companies
    ALTER COLUMN enabled_modules SET DEFAULT 'FINANCE,SALES,PROCUREMENT,POS,INVENTORY,REPORTS,HR';

UPDATE public.companies
SET enabled_modules = CASE
    WHEN enabled_modules IS NULL OR btrim(enabled_modules) = '' THEN 'FINANCE,SALES,PROCUREMENT,POS,INVENTORY,REPORTS,HR'
    ELSE enabled_modules || ',HR'
END
WHERE enabled_modules IS NULL
   OR btrim(enabled_modules) = ''
   OR NOT (',' || upper(replace(enabled_modules, ' ', '')) || ',' LIKE '%,HR,%');

-- ============================================================
-- 2. Ensure DISBURSE action and HR resources exist cleanly
-- ============================================================
INSERT INTO public.actions (action_code, action_name, description, category, display_order, status, is_system, created_at, version)
VALUES ('DISBURSE', 'Disburse', 'Disburse approved payroll or employee advances', 'FINANCIAL', 76, 'ACTIVE', TRUE, CURRENT_TIMESTAMP, 0)
ON CONFLICT (action_code) DO NOTHING;

INSERT INTO public.resources (resource_code, resource_name, module, description, status, is_system, created_at, version)
VALUES
    ('HR',            'Human Resources', 'HR', 'HR master domain',                'ACTIVE', TRUE, CURRENT_TIMESTAMP, 0),
    ('EMPLOYEE',      'Employee',        'HR', 'Employee records and profiles',   'ACTIVE', TRUE, CURRENT_TIMESTAMP, 0),
    ('ATTENDANCE',    'Attendance',      'HR', 'Time and attendance summaries',   'ACTIVE', TRUE, CURRENT_TIMESTAMP, 0),
    ('LEAVE_REQUEST', 'Leave Request',   'HR', 'Time-off and leave management',   'ACTIVE', TRUE, CURRENT_TIMESTAMP, 0),
    ('PAYROLL',       'Payroll',         'HR', 'Payroll execution and advances',  'ACTIVE', TRUE, CURRENT_TIMESTAMP, 0)
ON CONFLICT (resource_code) DO NOTHING;

-- ============================================================
-- 3. Seed all 13 HR & Payroll permissions (idempotent across JPA & Flyway columns)
-- ============================================================
WITH hr_perm_data(resource_code, action_code, permission_name, description) AS (
    VALUES
        ('HR',            'VIEW',    'View HR & Payroll',          'View HR module overview and configuration'),
        ('HR',            'UPDATE',  'Update HR Settings',         'Configure payroll rules, salary heads, and tax slabs'),
        ('EMPLOYEE',      'VIEW',    'View Employees',             'View employee directory and profiles'),
        ('EMPLOYEE',      'CREATE',  'Create Employees',           'Create new employee records'),
        ('EMPLOYEE',      'UPDATE',  'Update Employees',           'Update employee details and employment status'),
        ('ATTENDANCE',    'VIEW',    'View Attendance',            'View monthly attendance summaries'),
        ('ATTENDANCE',    'UPDATE',  'Update Attendance',          'Enter or import monthly attendance and leave'),
        ('LEAVE_REQUEST', 'VIEW',    'View Leave Requests',        'View employee leave requests'),
        ('LEAVE_REQUEST', 'APPROVE', 'Approve Leave Requests',     'Approve or reject employee leave requests'),
        ('PAYROLL',       'VIEW',    'View Payroll & Loans',       'View payroll runs and staff advances/loans'),
        ('PAYROLL',       'CREATE',  'Create & Calculate Payroll', 'Create payroll runs, request advances, and calculate pay'),
        ('PAYROLL',       'APPROVE', 'Approve Payroll & Loans',    'Approve payroll accrual vouchers and staff loans'),
        ('PAYROLL',       'DISBURSE','Disburse Payroll & Loans',   'Disburse net salaries and approved staff loans')
)
INSERT INTO public.permissions (
    code,
    name,
    resource,
    action,
    permission_code,
    permission_name,
    resource_id,
    action_id,
    description,
    status,
    is_system,
    created_at,
    updated_at,
    version
)
SELECT
    d.resource_code || '_' || d.action_code AS code,
    d.permission_name                       AS name,
    d.resource_code                         AS resource,
    d.action_code                           AS action,
    d.resource_code || '_' || d.action_code AS permission_code,
    d.permission_name                       AS permission_name,
    r.id                                    AS resource_id,
    a.id                                    AS action_id,
    d.description                           AS description,
    'ACTIVE'                                AS status,
    TRUE                                    AS is_system,
    CURRENT_TIMESTAMP                       AS created_at,
    CURRENT_TIMESTAMP                       AS updated_at,
    0                                       AS version
FROM hr_perm_data d
LEFT JOIN public.resources r ON r.resource_code = d.resource_code
LEFT JOIN public.actions a   ON a.action_code = d.action_code
WHERE NOT EXISTS (
    SELECT 1 FROM public.permissions p
    WHERE COALESCE(p.permission_code, p.code) = d.resource_code || '_' || d.action_code
       OR p.code = d.resource_code || '_' || d.action_code
)
ON CONFLICT DO NOTHING;

-- ============================================================
-- 4. Backfill role_permissions for active administrative & HR roles
--    Respects V37 tenant_id scoping and V48 enforce_role_permission_scope trigger.
-- ============================================================
WITH role_hr_matrix(role_code, permission_code) AS (
    SELECT r_code, p_code
    FROM (VALUES ('SUPER_ADMIN'), ('TENANT_ADMIN'), ('OWNER'), ('ADMIN'), ('HR_MANAGER')) AS r_codes(r_code)
    CROSS JOIN (VALUES
        ('HR_VIEW'), ('HR_UPDATE'),
        ('EMPLOYEE_VIEW'), ('EMPLOYEE_CREATE'), ('EMPLOYEE_UPDATE'),
        ('ATTENDANCE_VIEW'), ('ATTENDANCE_UPDATE'),
        ('LEAVE_REQUEST_VIEW'), ('LEAVE_REQUEST_APPROVE'),
        ('PAYROLL_VIEW'), ('PAYROLL_CREATE'), ('PAYROLL_APPROVE'), ('PAYROLL_DISBURSE')
    ) AS perms(p_code)
    UNION ALL
    SELECT 'HR_OFFICER', p_code
    FROM (VALUES
        ('HR_VIEW'),
        ('EMPLOYEE_VIEW'),
        ('ATTENDANCE_VIEW'), ('ATTENDANCE_UPDATE'),
        ('LEAVE_REQUEST_VIEW'), ('LEAVE_REQUEST_APPROVE')
    ) AS officer_perms(p_code)
)
INSERT INTO public.role_permissions (
    tenant_id,
    role_id,
    permission_id,
    assigned_by,
    assigned_at,
    active,
    data_scope
)
SELECT
    r.tenant_id,
    r.id,
    p.id,
    'system',
    CURRENT_TIMESTAMP,
    TRUE,
    CASE
        WHEN r.role_type = 'CUSTOM' AND r.company_id IS NOT NULL THEN 'OWN_COMPANY'
        ELSE 'ALL'
    END
FROM role_hr_matrix m
JOIN public.roles r
  ON upper(r.role_code) = m.role_code
 AND COALESCE(r.status, 'ACTIVE') = 'ACTIVE'
JOIN public.permissions p
  ON COALESCE(p.permission_code, p.code) = m.permission_code
 AND p.status = 'ACTIVE'
WHERE NOT EXISTS (
    SELECT 1 FROM public.role_permissions rp
    WHERE rp.role_id = r.id
      AND rp.permission_id = p.id
)
ON CONFLICT DO NOTHING;
