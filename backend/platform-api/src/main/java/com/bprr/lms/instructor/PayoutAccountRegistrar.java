package com.bprr.lms.instructor;

import java.util.UUID;

/**
 * Port: tokenizes payout destination details with the payout provider so the platform never stores raw bank data.
 * Implemented by the revenue module's payout gateway adapter.
 */
public interface PayoutAccountRegistrar {
    Registered register(UUID instructorUserId, String displayName, PayoutDetails details);

    record PayoutDetails(String method, String upiId, String accountNumber, String ifsc, String accountHolderName) {}

    record Registered(String providerRef, String masked) {}
}
