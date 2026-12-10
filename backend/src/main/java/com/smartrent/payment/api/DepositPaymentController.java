package com.smartrent.payment.api;

import com.smartrent.identity.application.Actor;
import com.smartrent.payment.application.DepositPaymentService;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!foundation-test")
@RequestMapping("/api/contracts/{id}/deposit")
public class DepositPaymentController {
  private final DepositPaymentService service;

  public DepositPaymentController(DepositPaymentService service) { this.service = service; }

  @GetMapping("/payment-instructions")
  public ResponseEntity<DepositPaymentService.View> instructions(@PathVariable UUID id) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.view(Actor.current(), id));
  }

  public record Report(UUID submissionKey, String note, Long revision) {}

  @PostMapping("/payment-report")
  public Object report(@PathVariable UUID id, @RequestBody Report body) {
    return service.report(Actor.current(), id, body.submissionKey(), body.note(), body.revision());
  }
}
