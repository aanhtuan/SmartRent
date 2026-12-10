package com.smartrent.payment.api;

import com.smartrent.identity.application.Actor;
import com.smartrent.payment.application.RepairPaymentService;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!foundation-test")
public class RepairPaymentController {
  private final RepairPaymentService service;
  public RepairPaymentController(RepairPaymentService service) {this.service=service;}
  public record Confirmation(Long revision,UUID submissionKey,String transferReference,String note,Boolean confirmed) {}
  @GetMapping("/api/maintenance-requests/{id}/repair-payments")
  Object list(@PathVariable UUID id,@RequestParam(defaultValue="1") int page,
      @RequestParam(name="page_size",defaultValue="20") int size) {
    return service.forRequest(Actor.current(),id,page,size);
  }
  @GetMapping("/api/technician-repair-payments")
  Object technician(@RequestParam(defaultValue="1") int page,
      @RequestParam(name="page_size",defaultValue="20") int size) {
    return service.forTechnician(Actor.current(),page,size);
  }
  @PostMapping("/api/maintenance-requests/{id}/repair-payments/{report}/confirm")
  Object confirm(@PathVariable UUID id,@PathVariable UUID report,@RequestBody Confirmation b) {
    return service.confirm(Actor.current(),id,report,b.revision(),b.submissionKey(),b.transferReference(),b.note(),b.confirmed());
  }
}
