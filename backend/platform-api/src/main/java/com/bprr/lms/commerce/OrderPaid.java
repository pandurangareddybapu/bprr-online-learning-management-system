package com.bprr.lms.commerce;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderPaid(UUID orderId, String orderNumber, UUID userId, long totalMinor, String currency, Instant paidAt, List<Line> lines) {
    public record Line(UUID orderItemId, UUID courseId, UUID instructorId, String title, long finalPriceMinor, long taxMinor) {}
}
