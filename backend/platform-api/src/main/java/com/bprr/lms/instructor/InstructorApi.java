package com.bprr.lms.instructor;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface InstructorApi {
    Optional<InstructorInfo> find(UUID userId);

    Map<UUID, InstructorInfo> findAll(Collection<UUID> userIds);

    boolean isApproved(UUID userId);

    Optional<PayoutAccount> payoutAccount(UUID userId);

    record PayoutAccount(UUID instructorUserId, String method, String providerRef, String masked) {}
}
