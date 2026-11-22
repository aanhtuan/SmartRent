package com.smartrent.maintenance.domain;
import java.time.Instant;
import java.util.UUID;
public record MaintenanceHistory(UUID id,String status,UUID actorId,String reason,Instant createdAt) {}
