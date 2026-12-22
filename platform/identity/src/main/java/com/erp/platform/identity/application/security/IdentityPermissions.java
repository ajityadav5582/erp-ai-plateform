package com.erp.platform.identity.application.security;

/**
 * Standard permissions for the Identity, Company, and Access Administration module.
 */
public final class IdentityPermissions {

    private IdentityPermissions() {}

    // Users
    public static final String USER_VIEW = "USER_VIEW";
    public static final String USER_CREATE = "USER_CREATE";
    public static final String USER_UPDATE = "USER_UPDATE";
    public static final String USER_DEACTIVATE = "USER_DEACTIVATE";
    public static final String USER_DELETE = "USER_DELETE";

    // Roles
    public static final String ROLE_VIEW = "ROLE_VIEW";
    public static final String ROLE_CREATE = "ROLE_CREATE";
    public static final String ROLE_UPDATE = "ROLE_UPDATE";
    public static final String ROLE_DEACTIVATE = "ROLE_DEACTIVATE";
    public static final String ROLE_DELETE = "ROLE_DELETE";

    // Companies
    public static final String COMPANY_VIEW = "COMPANY_VIEW";
    public static final String COMPANY_CREATE = "COMPANY_CREATE";
    public static final String COMPANY_UPDATE = "COMPANY_UPDATE";
    public static final String COMPANY_DELETE = "COMPANY_DELETE";

    // Branches
    public static final String BRANCH_VIEW = "BRANCH_VIEW";
    public static final String BRANCH_CREATE = "BRANCH_CREATE";
    public static final String BRANCH_UPDATE = "BRANCH_UPDATE";
    public static final String BRANCH_DELETE = "BRANCH_DELETE";

    // Departments
    public static final String DEPARTMENT_VIEW = "DEPARTMENT_VIEW";
    public static final String DEPARTMENT_CREATE = "DEPARTMENT_CREATE";
    public static final String DEPARTMENT_UPDATE = "DEPARTMENT_UPDATE";
    public static final String DEPARTMENT_DELETE = "DEPARTMENT_DELETE";

    // Fiscal Years
    public static final String FISCAL_YEAR_VIEW = "FISCAL_YEAR_VIEW";
    public static final String FISCAL_YEAR_UPDATE = "FISCAL_YEAR_UPDATE";

    // Invoice Design Settings
    public static final String INVOICE_SETTINGS_VIEW = "INVOICE_SETTINGS_VIEW";
    public static final String INVOICE_SETTINGS_UPDATE = "INVOICE_SETTINGS_UPDATE";

    // Permissions
    public static final String PERMISSION_VIEW = "PERMISSION_VIEW";
}
