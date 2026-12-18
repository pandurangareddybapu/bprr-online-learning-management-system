package com.bprr.lms.shared.security;

/** Fine-grained permissions (seeded in V2__identity.sql). Used in @PreAuthorize("hasAuthority('...')"). */
public final class Permissions {
    public static final String COURSE_MODERATE = "course:moderate";
    public static final String INSTRUCTOR_APPROVE = "instructor:approve";
    public static final String USER_MANAGE = "user:manage";
    public static final String REFUND_APPROVE = "refund:approve";
    public static final String COMMISSION_MANAGE = "commission:manage";
    public static final String PAYOUT_MANAGE = "payout:manage";
    public static final String CATALOG_MANAGE = "catalog:manage";
    public static final String REPORT_VIEW = "report:view";
    public static final String AUDIT_VIEW = "audit:view";

    private Permissions() {}
}
