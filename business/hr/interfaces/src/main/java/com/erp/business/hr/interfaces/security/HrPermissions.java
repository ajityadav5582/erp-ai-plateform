package com.erp.business.hr.interfaces.security;

public final class HrPermissions {

    public static final String MODULE_HR = "HR";

    public static final String HR_VIEW = "HR_VIEW";
    public static final String HR_CONFIG_UPDATE = "HR_UPDATE";

    public static final String EMPLOYEE_VIEW = "EMPLOYEE_VIEW";
    public static final String EMPLOYEE_CREATE = "EMPLOYEE_CREATE";
    public static final String EMPLOYEE_UPDATE = "EMPLOYEE_UPDATE";

    public static final String ATTENDANCE_VIEW = "ATTENDANCE_VIEW";
    public static final String ATTENDANCE_UPDATE = "ATTENDANCE_UPDATE";

    public static final String LEAVE_VIEW = "LEAVE_REQUEST_VIEW";
    public static final String LEAVE_APPROVE = "LEAVE_REQUEST_APPROVE";

    public static final String PAYROLL_VIEW = "PAYROLL_VIEW";
    public static final String PAYROLL_CREATE = "PAYROLL_CREATE";
    public static final String PAYROLL_APPROVE = "PAYROLL_APPROVE";
    public static final String PAYROLL_DISBURSE = "PAYROLL_DISBURSE";

    private HrPermissions() {
    }
}
