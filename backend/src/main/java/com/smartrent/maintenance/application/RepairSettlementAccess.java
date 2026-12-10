package com.smartrent.maintenance.application;

import com.smartrent.identity.application.Actor;
import com.smartrent.maintenance.domain.*;
import com.smartrent.maintenance.domain.TechnicianModels.Report;
import com.smartrent.maintenance.persistence.TechnicianStore;
import com.smartrent.room.application.RoomAccess;
import com.smartrent.shared.api.*;
import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public Maintenance use case: Payment never reads or mutates Maintenance tables. */
@Service
@Profile("!foundation-test")
public class RepairSettlementAccess {
  private final MaintenanceRepository requests;
  private final MaintenanceQueries visible;
  private final TechnicianAccess technicians;
  private final TechnicianStore store;
  private final RoomAccess rooms;

  public RepairSettlementAccess(MaintenanceRepository requests, MaintenanceQueries visible,
      TechnicianAccess technicians, TechnicianStore store, RoomAccess rooms) {
    this.requests=requests; this.visible=visible; this.technicians=technicians;
    this.store=store; this.rooms=rooms;
  }

  public record Feedback(String status, String note, Instant createdAt) {}
  public record Quote(UUID reportId, UUID requestId, UUID technicianUserId, Long amount,
      UUID paymentQrMediaId, String workDescription, Instant createdAt, String status,
      long revision, Feedback tenantFeedback) {}

  @Transactional(readOnly=true)
  public PageResponse<Quote> forRequest(Actor actor, UUID id, int page, int size) {
    actor.requireLandlord(); var m=visible.visible(id,actor);
    return new PageResponse<>(store.quotes(id,PageResponse.offset(page,size),size).stream()
        .map(r->quote(m,r)).toList(),page,size);
  }

  @Transactional(readOnly=true)
  public PageResponse<Quote> forTechnician(Actor actor, int page, int size) {
    technicians.technician(actor);
    // Only own financial summaries survive assignment closure. No job, tenant or room data.
    return new PageResponse<>(store.technicianQuotes(actor.id(),PageResponse.offset(page,size),size)
        .stream().map(r->quote(requests.find(store.assignment(r.assignmentId()).requestId(),false),r))
        .map(q->new Quote(q.reportId(),q.requestId(),q.technicianUserId(),q.amount(),null,
            q.workDescription(),q.createdAt(),q.status(),0,null)).toList(),page,size);
  }

  @Transactional
  public Quote lockForPayment(Actor actor, UUID id, UUID reportId) {
    actor.requireLandlord(); var old=visible.visible(id,actor);
    // Same order as assignment/review commands; tenant decisions share the room/workflow lock.
    store.lockOwner(actor.id()); rooms.lockForTenancy(old.roomId);
    var m=requests.find(id,true); var r=store.report(reportId);
    if(r==null || r.repairAmount()==null
        || !store.assignment(r.assignmentId()).requestId().equals(id))throw ApiFailure.missing();
    return quote(m,r);
  }

  private Quote quote(Maintenance m, Report report) {
    var history=requests.history(m.id);
    var awaiting=history.stream().filter(h->h.status().equals("AWAITING_CONFIRMATION"))
        .reduce((a,b)->b).orElse(null);
    var last=history.isEmpty()?null:history.getLast();
    UUID cycle=report.decision()==null?null:store.confirmationHistory(report.id());
    boolean sameCycle=cycle!=null && awaiting!=null && cycle.equals(awaiting.id());
    String state;
    if("REJECTED".equals(report.decision()))state="REJECTED";
    else if(report.decision()==null) {
      var current=store.current(m.id);
      state=m.status.equals("PROCESSING") && current!=null
          && current.id().equals(report.assignmentId())?"AWAITING_REVIEW":"SUPERSEDED";
    } else if(sameCycle && m.status.equals("AWAITING_CONFIRMATION"))state="AWAITING_TENANT";
    else if(sameCycle && m.status.equals("COMPLETED"))state=report.repairAmount()==0?"NO_CHARGE":"READY_TO_PAY";
    else state="SUPERSEDED";
    Feedback feedback=sameCycle && last!=null
        && Set.of("COMPLETED","PROCESSING").contains(last.status())
        ?new Feedback(last.status(),last.reason(),last.createdAt()):null;
    return new Quote(report.id(),m.id,report.authorId(),report.repairAmount(),report.paymentQrMediaId(),
        report.description(),report.createdAt(),state,m.workflowRevision,feedback);
  }
}
