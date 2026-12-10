package com.smartrent.payment.domain;

import java.time.Instant;
import java.util.UUID;

public record RepairPaymentReceipt(UUID reportId, UUID requestId, UUID paidBy,
    UUID technicianUserId, long amount, String transferReference, String note,
    UUID submissionKey, String requestDigest, Instant paidAt) {}
