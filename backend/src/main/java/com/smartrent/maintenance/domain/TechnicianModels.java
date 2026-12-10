package com.smartrent.maintenance.domain;

import java.time.Instant;
import java.util.UUID;

public final class TechnicianModels {
  private TechnicianModels() {}
  public record Technician(UUID id, UUID userId, UUID landlordId, String fullName,
      String phoneNumber, boolean isActive, long revision, Instant createdAt) {}
  public record Assignment(UUID id, UUID requestId, UUID technicianId, String instructions,
      UUID assignedBy, Instant createdAt, Instant endedAt) {}
  public record Report(UUID id, UUID assignmentId, UUID authorId, String kind, String description,
      Instant createdAt, String decision, String reviewReason, Instant reviewedAt, java.util.List<UUID> mediaIds,
      Long repairAmount, UUID paymentQrMediaId) {}
  public record Job(UUID id, String roomCode, String propertyName, String address,
      String originalDescription, String priority, String status, long workflowRevision,
      Assignment assignment) {}
}
