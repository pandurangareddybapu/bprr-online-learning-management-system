package com.bprr.lms.commerce;

import java.util.UUID;

public record RefundDecided(UUID refundId, UUID orderId, UUID userId, String status, long amountMinor, String note) {}
