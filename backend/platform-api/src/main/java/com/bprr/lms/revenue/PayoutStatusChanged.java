package com.bprr.lms.revenue;

import java.util.UUID;

public record PayoutStatusChanged(UUID payoutId, UUID instructorId, long amountMinor, String status, String reason) {}
