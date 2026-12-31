package com.erp.business.hr.application.model;

public final class HrEnums {

    private HrEnums() {
    }

    public enum PayCycle {
        MONTHLY, WEEKLY, BIWEEKLY, DAILY_WAGE
    }

    public enum AttendanceMode {
        MANUAL_SUMMARY, DAILY_LOG, BIOMETRIC_IMPORT
    }

    public enum EmploymentType {
        FULL_TIME, PART_TIME, CONTRACT, DAILY_WAGE
    }

    public enum EmployeeStatus {
        ACTIVE, ON_LEAVE, RESIGNED, TERMINATED
    }

    public enum MaritalStatus {
        SINGLE, MARRIED
    }

    public enum Gender {
        MALE, FEMALE, OTHER
    }

    public enum PayrollRunStatus {
        DRAFT, CALCULATED, APPROVED, DISBURSED, CANCELLED
    }

    public enum PayrollItemPaymentStatus {
        PENDING, ON_HOLD, PAID
    }

    public enum PayrollLoanType {
        ADVANCE, LOAN
    }

    public enum PayrollLoanStatus {
        REQUESTED, APPROVED, DISBURSED, CLOSED, CANCELLED
    }

    public enum LoanInstallmentStatus {
        PENDING, DEDUCTED, SKIPPED, PAID_DIRECT
    }
}
