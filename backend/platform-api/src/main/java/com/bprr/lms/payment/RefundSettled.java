package com.bprr.lms.payment;

import java.util.UUID;

/** @param succeeded false when the provider reported the refund as failed */
public record RefundSettled(UUID paymentId, UUID refundRequestId, String providerRefundId, long amountMinor, boolean succeeded, String reason) {}
