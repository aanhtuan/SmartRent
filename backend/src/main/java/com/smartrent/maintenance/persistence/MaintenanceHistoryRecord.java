package com.smartrent.maintenance.persistence;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity
@Table(name="maintenance_status_history")
class MaintenanceHistoryRecord {
 @Id UUID id;
 @Column(name="request_id") UUID requestId;
 String status;
 @Column(name="actor_id") UUID actorId;
 String reason;
 @Column(name="created_at") Instant createdAt;
}
