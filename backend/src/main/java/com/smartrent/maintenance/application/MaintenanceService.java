package com.smartrent.maintenance.application;

import com.smartrent.aiintegration.domain.Classification;
import com.smartrent.contract.application.ContractQueries;
import com.smartrent.identity.application.Actor;
import com.smartrent.maintenance.domain.*;
import com.smartrent.room.application.RoomAccess;
import com.smartrent.shared.api.*;
import com.smartrent.shared.application.*;
import com.smartrent.tenant.application.TenantAccess;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class MaintenanceService {
  private final MaintenanceRepository repo;
  private final com.smartrent.maintenance.persistence.MaintenanceCommandStore commands;
  private final MaintenanceQueries queries;
  private final RoomAccess rooms;
  private final TenantAccess tenants;
  private final ContractQueries contracts;
  private final SubmissionDigest digests;
  private final PreviewTokens tokens;
  private final ApplicationEventPublisher events;
  private final com.smartrent.maintenance.persistence.TechnicianStore technicianStore;

  public MaintenanceService(
      MaintenanceRepository r,
      MaintenanceQueries q,
      RoomAccess rooms,
      TenantAccess t,
      ContractQueries c,
      SubmissionDigest d,
      PreviewTokens p,
      ApplicationEventPublisher e,
      com.smartrent.maintenance.persistence.MaintenanceCommandStore commands,
      com.smartrent.maintenance.persistence.TechnicianStore technicianStore) {
    this.technicianStore = technicianStore;
    this.commands = commands;
    repo = r;
    queries = q;
    this.rooms = rooms;
    tenants = t;
    contracts = c;
    digests = d;
    tokens = p;
    events = e;
  }

  @Transactional(readOnly = true)
  public void eligible(Actor a, UUID room) {
    a.requireTenant();
    if (room == null) throw ApiFailure.invalid();
    if (!rooms.active(room) || !contracts.entitled(room, a.id())) throw ApiFailure.state();
  }

  public record Submission(Maintenance value, boolean created) {}

  private void metadata(Maintenance m, String state, Classification c) {
    m.aiClassificationStatus = state;
    m.category = c == null ? null : c.category();
    m.priority = c == null ? null : c.priority();
    m.aiSummary = c == null ? null : c.summary();
    m.aiConfidence = c == null ? null : BigDecimal.valueOf(c.confidence());
    m.aiMissingInformation =
        c == null ? new String[0] : c.missingInformation().toArray(String[]::new);
  }

  @Transactional
  public Submission submit(Actor a, UUID room, String description, UUID key, String token) {
    a.requireTenant();
    Inputs.text(description, 5000);
    if (room == null || key == null) throw ApiFailure.invalid();
    var tenant = tenants.own(a);
    // Serialize retries by creator, then lock property/room in the common order.
    repoLock(tenant.id);
    String digest = digests.digest(room, description);
    var existing = repo.submission(tenant.id, key);
    if (existing != null) {
      if (!existing.submissionDigest.equals(digest)) throw ApiFailure.conflict();
      return new Submission(existing, false);
    }
    rooms.lockForTenancy(room);
    eligible(a, room);
    String state = "NOT_REQUESTED";
    Classification classification = null;
    if (token != null) {
      var p = tokens.decode(token, a.id(), room, digest);
      state = p.state();
      classification = p.classification();
    }
    var m = new Maintenance();
    m.tenantProfileId = tenant.id;
    m.roomId = room;
    m.originalDescription = description;
    m.submissionKey = key;
    m.submissionDigest = digest;
    m.status = "PENDING";
    m.updatedByUserId = a.id();
    metadata(m, state, classification);
    m = repo.save(m);
    events.publishEvent(
        new BusinessNotice(rooms.owner(room), "MAINTENANCE_CREATED", "maintenance_request", m.id));
    return new Submission(m, true);
  }

  @Transactional
  public Submission submitManual(
      Actor actor, UUID room, String description, UUID key, String category, String priority) {
    Inputs.choice(
        category,
        "ELECTRICITY",
        "PLUMBING",
        "INTERNET",
        "AIR_CONDITIONER",
        "FURNITURE",
        "CLEANING",
        "NOISE",
        "SECURITY",
        "OTHER");
    Inputs.choice(priority, "LOW", "MEDIUM", "HIGH");
    var result = submit(actor, room, description, key, null);
    var m = result.value();
    if (!result.created()) {
      if (!java.util.Objects.equals(m.category, category)
          || !java.util.Objects.equals(m.priority, priority)) throw ApiFailure.conflict();
      return result;
    }
    m.category = category;
    m.priority = priority;
    return new Submission(repo.save(m), true);
  }

  @Transactional(readOnly = true)
  public List<MaintenanceHistory> history(Actor actor, UUID id) {
    queries.visible(id, actor);
    return repo.history(id);
  }

  private void repoLock(UUID creator) {
    repo.lockSubmissions(creator);
  }

  @Transactional
  public Maintenance status(Actor a, UUID id, String next, String reason) {
    return status(a, id, next, reason, null);
  }

  @Transactional
  public Maintenance command(
      Actor a, UUID id, String next, String reason, Long revision, UUID key) {
    var visible = queries.visible(id, a);
    rooms.lockForTenancy(visible.roomId);
    if (key == null) throw ApiFailure.invalid();
    String digest = CommandDigest.of(next, reason, revision);
    var old = commands.digest(id, a.id(), key);
    if (old != null) {
      if (!old.equals(digest)) throw ApiFailure.conflict();
      return queries.visible(id, a);
    }
    var result = status(a, id, next, reason, revision);
    commands.add(id, a.id(), key, digest);
    return result;
  }

  @Transactional
  public Maintenance status(Actor a, UUID id, String next, String reason, Long revision) {
    return transition(a,id,next,reason,revision,false);
  }

  /** Technician report review is the only handover path while an assignment is active. */
  @Transactional
  public Maintenance reviewedResult(Actor actor,UUID id,String reason,Long revision) {
    actor.requireLandlord();
    return transition(actor,id,"AWAITING_CONFIRMATION",reason,revision,true);
  }

  private Maintenance transition(Actor a, UUID id, String next, String reason, Long revision, boolean reviewedResult) {
    a.requireRentalRole();
    var old = queries.visible(id, a);
    rooms.lockForTenancy(old.roomId);
    var m = repo.find(id, true);
    Inputs.choice(next, "PROCESSING", "AWAITING_CONFIRMATION", "COMPLETED", "CANCELLED");
    // A retry of the immediately preceding command is harmless. An older command
    // cannot undo subsequent work because its expected revision no longer matches.
    if (revision != null && revision != m.workflowRevision) {
      var h = repo.history(id);
      var last = h.isEmpty() ? null : h.getLast();
      if (revision + 1 == m.workflowRevision
          && m.status.equals(next)
          && last != null
          && last.actorId().equals(a.id())
          && Objects.equals(last.reason(), reason)) return m;
      throw ApiFailure.conflict();
    }
    boolean owner = a.landlord();
    boolean allowed =
        owner
                && m.status.equals("PENDING")
                && (next.equals("PROCESSING") || next.equals("CANCELLED"))
            || owner
                && m.status.equals("PROCESSING")
                && (next.equals("AWAITING_CONFIRMATION") || next.equals("CANCELLED"))
            || !owner
                && m.status.equals("AWAITING_CONFIRMATION")
                && (next.equals("COMPLETED") || next.equals("PROCESSING"))
            || !owner && m.status.equals("COMPLETED") && next.equals("PROCESSING");
    if (!allowed) {
      if (!owner && !Set.of("AWAITING_CONFIRMATION", "COMPLETED").contains(m.status))
        throw new ApiFailure(403, "FORBIDDEN", "Chỉ chủ trọ tiếp nhận hoặc hủy yêu cầu.");
      throw ApiFailure.state();
    }
    if(owner && next.equals("AWAITING_CONFIRMATION") && !reviewedResult && technicianStore.current(id)!=null)
      throw new ApiFailure(422,"REVIEW_REQUIRED","Công việc đang giao thợ. Hãy duyệt báo cáo kết quả để gửi người thuê nghiệm thu.");
    if ((next.equals("COMPLETED")
            || next.equals("AWAITING_CONFIRMATION")
            || (!owner && next.equals("PROCESSING")))
        && revision == null) throw ApiFailure.conflict();
    if (next.equals("CANCELLED")) {
      Inputs.text(reason, 500);
      m.cancellationReason = reason;
    } else {
      if (next.equals("AWAITING_CONFIRMATION") || (!owner && next.equals("PROCESSING")))
        Inputs.text(reason, 1000);
      if (next.equals("AWAITING_CONFIRMATION")) m.completionNote = reason;
    }
    m.actionNote = reason;
    m.status = next;
    if (next.equals("COMPLETED") || next.equals("CANCELLED") || (!owner && next.equals("PROCESSING"))) {
      var assignment=technicianStore.current(id);
      technicianStore.end(id);
      if(assignment!=null)events.publishEvent(new BusinessNotice(
          technicianStore.technician(assignment.technicianId()).userId(),
          "TECHNICIAN_UNASSIGNED","maintenance_request",id));
    }
    m.workflowRevision++;
    m.updatedByUserId = a.id();
    m = repo.save(m);
    events.publishEvent(
        new BusinessNotice(
            owner ? tenants.user(m.tenantProfileId) : rooms.owner(m.roomId),
            "MAINTENANCE_UPDATED",
            "maintenance_request",
            m.id));
    return m;
  }

  @Transactional
  public Maintenance classification(Actor a, UUID id, Instant version, Classification result) {
    var old = queries.visible(id, a);
    rooms.lockForTenancy(old.roomId);
    var m = repo.find(id, true);
    if (!m.updatedAt.equals(version)) throw ApiFailure.conflict();
    metadata(m, result.missingInformation().isEmpty() ? "CLASSIFIED" : "NEEDS_INFORMATION", result);
    m.updatedByUserId = a.id();
    return repo.save(m);
  }
}
