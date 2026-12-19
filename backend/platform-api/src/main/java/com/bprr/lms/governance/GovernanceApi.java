package com.bprr.lms.governance;

import java.util.UUID;

public interface GovernanceApi {
    /** Opens (or returns the existing open) moderation case for a resource. */
    UUID openCase(String resourceType, UUID resourceId, String reason, String details, UUID reportedBy);

    void resolveCasesFor(String resourceType, UUID resourceId, String resolution, UUID resolvedBy);
}
