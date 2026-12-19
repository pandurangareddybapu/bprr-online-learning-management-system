package com.bprr.lms.commerce;

import java.util.List;
import java.util.UUID;

public record OrderRefunded(UUID orderId, UUID refundId, UUID userId, long amountMinor, List<Line> lines) {
    public record Line(UUID orderItemId, UUID courseId, UUID instructorId, long refundedMinor, long taxMinor) {}
}
