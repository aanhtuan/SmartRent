package com.smartrent.maintenance.api;

import com.smartrent.identity.application.Actor;
import com.smartrent.maintenance.application.*;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!foundation-test")
public class TechnicianController {
  private final TechnicianRoster roster;
  private final TechnicianJobs jobs;
  public TechnicianController(TechnicianRoster roster,TechnicianJobs jobs) {this.roster=roster;this.jobs=jobs;}
  public record Provision(String email,String password,String fullName,String phoneNumber) {
    @Override public String toString(){return "Provision[REDACTED]";}
  }
  public record Revision(Long revision) {}
  public record AssignmentInput(UUID technicianId,String instructions,Long revision,UUID submissionKey) {}
  public record Command(Long revision,UUID submissionKey) {}
  public record ReportInput(String kind,String description,Long revision,UUID submissionKey,java.util.List<UUID> mediaIds,java.math.BigDecimal repairAmount,UUID paymentQrMediaId) {}
  public record ReviewInput(String decision,String reason,Long revision,UUID submissionKey) {}
  @GetMapping("/api/technicians")
  Object list(@RequestParam(defaultValue="1") int page,@RequestParam(name="page_size",defaultValue="20") int size) {return roster.list(Actor.current(),page,size);}
  @PostMapping("/api/technicians/provision") @ResponseStatus(HttpStatus.CREATED)
  Object provision(@RequestBody Provision b) {return roster.provision(Actor.current(),b.email(),b.password(),b.fullName(),b.phoneNumber());}
  @PostMapping("/api/technicians/{id}/disable")
  Object disable(@PathVariable UUID id,@RequestBody Revision b) {return roster.disable(Actor.current(),id,b.revision());}
  @GetMapping("/api/technician-jobs")
  Object jobs(@RequestParam(defaultValue="1") int page,@RequestParam(name="page_size",defaultValue="20") int size) {return jobs.list(Actor.current(),page,size);}
  @GetMapping("/api/technician-jobs/{id}")
  Object job(@PathVariable UUID id) {return jobs.job(Actor.current(),id);}
  @GetMapping("/api/maintenance-requests/{id}/assignment")
  Object assignment(@PathVariable UUID id) {var assignment=jobs.assignment(Actor.current(),id);return assignment==null?com.fasterxml.jackson.databind.node.NullNode.getInstance():assignment;}
  @PostMapping("/api/maintenance-requests/{id}/assignment")
  Object assign(@PathVariable UUID id,@RequestBody AssignmentInput b) {return jobs.assign(Actor.current(),id,b.technicianId(),b.instructions(),b.revision(),b.submissionKey());}
  @PostMapping("/api/maintenance-requests/{id}/assignment/revoke") @ResponseStatus(HttpStatus.NO_CONTENT)
  void revoke(@PathVariable UUID id,@RequestBody Command b) {jobs.revoke(Actor.current(),id,b.revision(),b.submissionKey());}
  @GetMapping({"/api/maintenance-requests/{id}/work-reports","/api/technician-jobs/{id}/work-reports"})
  Object reports(@PathVariable UUID id,@RequestParam(defaultValue="1") int page,@RequestParam(name="page_size",defaultValue="20") int size) {return jobs.reports(Actor.current(),id,page,size);}
  @PostMapping("/api/technician-jobs/{id}/work-reports") @ResponseStatus(HttpStatus.CREATED)
  Object report(@PathVariable UUID id,@RequestBody ReportInput b) {return jobs.report(Actor.current(),id,b.kind(),b.description(),b.revision(),b.submissionKey(),b.mediaIds(),b.repairAmount(),b.paymentQrMediaId());}
  @PostMapping("/api/maintenance-requests/{id}/work-reports/{report}/review")
  Object review(@PathVariable UUID id,@PathVariable UUID report,@RequestBody ReviewInput b) {return jobs.review(Actor.current(),id,report,b.decision(),b.reason(),b.revision(),b.submissionKey());}
}
