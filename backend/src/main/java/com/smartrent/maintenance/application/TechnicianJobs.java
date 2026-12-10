package com.smartrent.maintenance.application;

import com.smartrent.identity.application.Actor;
import com.smartrent.maintenance.domain.*;
import com.smartrent.maintenance.domain.TechnicianModels.*;
import com.smartrent.maintenance.persistence.TechnicianStore;
import com.smartrent.room.application.RoomAccess;
import com.smartrent.shared.api.*;
import com.smartrent.shared.application.*;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class TechnicianJobs {
  private final TechnicianStore store;
  private final TechnicianAccess access;
  private final TechnicianRoster roster;
  private final MaintenanceRepository requests;
  private final MaintenanceQueries visible;
  private final MaintenanceService workflow;
  private final MaintenanceWorkLogService logs;
  private final RoomAccess rooms;
  private final ApplicationEventPublisher events;
  private final com.smartrent.media.application.MediaStorageService media;
  public TechnicianJobs(TechnicianStore store,TechnicianAccess access,TechnicianRoster roster,
      MaintenanceRepository requests,MaintenanceQueries visible,MaintenanceService workflow,
      MaintenanceWorkLogService logs,RoomAccess rooms,ApplicationEventPublisher events,com.smartrent.media.application.MediaStorageService media) {
    this.media=media;
    this.store=store;this.access=access;this.roster=roster;this.requests=requests;this.visible=visible;
    this.workflow=workflow;this.logs=logs;this.rooms=rooms;this.events=events;
  }
  @Transactional(readOnly=true)
  public PageResponse<Job> list(Actor actor,int page,int size) {
    int offset=PageResponse.offset(page,size);var t=access.technician(actor);
    return new PageResponse<>(store.jobs(t.id(),offset,size).stream().map(id->job(actor,id)).toList(),page,size);
  }
  @Transactional(readOnly=true)
  public Job job(Actor actor,UUID id) {
    var assignment=access.assigned(actor,id,false);var m=requests.find(id,false);
    var location=rooms.repairLocation(m.roomId);
    return new Job(m.id,location.roomCode(),location.propertyName(),location.address(),
        m.originalDescription,m.priority,m.status,m.workflowRevision,assignment);
  }
  @Transactional(readOnly=true)
  public Assignment assignment(Actor actor,UUID id) {actor.requireLandlord();visible.visible(id,actor);return store.current(id);}
  private Maintenance lock(Actor actor,UUID id) {
    var old=visible.visible(id,actor);rooms.lockForTenancy(old.roomId);return requests.find(id,true);
  }
  private void revision(Maintenance m,Long revision) {
    if(revision==null)throw ApiFailure.invalid();if(revision!=m.workflowRevision)throw ApiFailure.conflict();
  }
  private void advance(Maintenance m,Actor actor) {
    m.workflowRevision++;m.updatedByUserId=actor.id();m.actionNote=null;requests.save(m);
  }
  private void notice(UUID user,String type,UUID id) {events.publishEvent(new BusinessNotice(user,type,"maintenance_request",id));}
  private void requiredKey(UUID key) {if(key==null)throw ApiFailure.invalid();}

  @Transactional
  public Assignment assign(Actor actor,UUID id,UUID technician,String instructions,Long revision,UUID key) {
    actor.requireLandlord();requiredKey(key);Inputs.text(instructions,2000);store.lockOwner(actor.id());
    var m=lock(actor,id);String digest=CommandDigest.of("assign",id,technician,instructions,revision);
    UUID old=store.receipt(actor.id(),key,digest);if(old!=null)return store.assignment(old);
    revision(m,revision);if(!m.status.equals("PROCESSING"))throw ApiFailure.state();
    var t=roster.owned(actor,technician);if(!t.isActive())throw ApiFailure.state();
    var previous=store.current(id);store.end(id);
    var result=store.assign(id,technician,actor.id(),instructions);advance(m,actor);
    store.receipt(actor.id(),key,digest,result.id());
    if(previous!=null)notice(store.technician(previous.technicianId()).userId(),"TECHNICIAN_UNASSIGNED",id);
    notice(t.userId(),"TECHNICIAN_ASSIGNED",id);
    return result;
  }
  @Transactional
  public void revoke(Actor actor,UUID id,Long revision,UUID key) {
    actor.requireLandlord();requiredKey(key);store.lockOwner(actor.id());var m=lock(actor,id);
    String digest=CommandDigest.of("revoke",id,revision);
    if(store.receipt(actor.id(),key,digest)!=null)return;
    revision(m,revision);var old=store.current(id);if(old==null)throw ApiFailure.state();
    store.end(id);advance(m,actor);store.receipt(actor.id(),key,digest,id);
    notice(store.technician(old.technicianId()).userId(),"TECHNICIAN_UNASSIGNED",id);
  }
  @Transactional(readOnly=true)
  public PageResponse<Report> reports(Actor actor,UUID id,int page,int size) {
    int offset=PageResponse.offset(page,size);UUID assignment=null;
    if(actor.technician())assignment=access.assigned(actor,id,false).id();
    else {actor.requireLandlord();visible.visible(id,actor);}
    return new PageResponse<>(store.reports(id,assignment,offset,size),page,size);
  }
  @Transactional
  public Report report(Actor actor,UUID id,String kind,String description,Long revision,UUID key,List<UUID> mediaIds,java.math.BigDecimal repairAmount,UUID qr) {
    var evidence=mediaIds==null?List.<UUID>of():mediaIds;
    if(evidence.size()>10 || evidence.stream().anyMatch(Objects::isNull) || evidence.stream().distinct().count()!=evidence.size())throw ApiFailure.invalid();
    requiredKey(key);Inputs.choice(kind,"PROGRESS","RESULT");Inputs.text(description,2000);
    Long amount=null;
    try {if(repairAmount!=null)amount=repairAmount.longValueExact();}
    catch(ArithmeticException invalid){throw ApiFailure.invalid();}
    if(kind.equals("RESULT")) {
      if(amount==null || amount<0 || amount>999999999999L || (amount>0)!=(qr!=null))
        throw new ApiFailure(400,"VALIDATION_ERROR","Báo kết quả cần nhập chi phí; chi phí lớn hơn 0 cần kèm ảnh QR nhận tiền.");
    } else if(amount!=null || qr!=null)throw ApiFailure.invalid();
    if(qr!=null && evidence.contains(qr))throw ApiFailure.invalid();
    var t=access.technician(actor);store.lockOwner(t.landlordId());var a=access.assigned(actor,id,true);
    var old=requests.find(id,false);rooms.lockForTenancy(old.roomId);var m=requests.find(id,true);
    // Recheck after obtaining the workflow lock (closure/reopen can revoke access).
    a=access.assigned(actor,id,true);
    String digest=CommandDigest.of("report",id,a.id(),kind,description,revision,evidence.stream().sorted().toList(),amount,qr);
    UUID previous=store.receipt(actor.id(),key,digest);if(previous!=null)return store.report(previous);
    var files=new ArrayList<>(evidence);if(qr!=null)files.add(qr);
    revision(m,revision);media.repairEvidence(actor,id,files);
    if(evidence.stream().anyMatch(store::paymentQr) || qr!=null && store.reportEvidence(qr))throw ApiFailure.invalid();
    var result=store.addReport(a.id(),actor.id(),kind,description,amount,qr);
    for(var image:evidence)store.attach(result.id(),image);
    advance(m,actor);
    store.receipt(actor.id(),key,digest,result.id());
    events.publishEvent(new BusinessNotice(t.landlordId(),"TECHNICIAN_REPORT","maintenance_request",id));
    return store.report(result.id());
  }
  @Transactional
  public Report review(Actor actor,UUID id,UUID reportId,String decision,String reason,Long revision,UUID key) {
    actor.requireLandlord();requiredKey(key);Inputs.choice(decision,"APPROVED","REJECTED");Inputs.text(reason,1000);
    store.lockOwner(actor.id());var m=lock(actor,id);
    var report=store.report(reportId);if(report==null)throw ApiFailure.missing();
    var assignment=store.assignment(report.assignmentId());
    if(!assignment.requestId().equals(id))throw ApiFailure.missing();
    String digest=CommandDigest.of("review",id,reportId,decision,reason,revision);
    if(store.receipt(actor.id(),key,digest)!=null)return store.report(reportId);
    revision(m,revision);
    if(report.decision()!=null || !m.status.equals("PROCESSING") || assignment.endedAt()!=null
        || !report.kind().equals("RESULT"))throw ApiFailure.state();
    UUID confirmationHistory=null;
    if(decision.equals("APPROVED")) {
      var t=store.technician(assignment.technicianId());
      logs.add(actor,id,t.fullName(),report.description());
      workflow.reviewedResult(actor,id,reason,revision);
      confirmationHistory=requests.history(id).getLast().id();
    } else advance(m,actor);
    store.review(reportId,actor.id(),decision,reason,confirmationHistory);
    store.receipt(actor.id(),key,digest,reportId);
    notice(report.authorId(),decision.equals("APPROVED")?"TECHNICIAN_REPORT_APPROVED":"TECHNICIAN_REPORT_REJECTED",id);
    return store.report(reportId);
  }
}
