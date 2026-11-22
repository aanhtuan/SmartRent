package com.smartrent.payment.api;

import com.smartrent.identity.application.Actor;
import com.smartrent.payment.application.InvoiceService;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!foundation-test")
@RequestMapping("/api/invoices")
public class InvoiceController {
  private final InvoiceService s;

  public InvoiceController(InvoiceService s) {
    this.s = s;
  }

  public record Create(
      UUID contractId,
      LocalDate billingPeriod,
      LocalDate dueDate,
      List<InvoiceService.Item> items,
      String adjustmentReason) {}

  public record FromReading(UUID contractId, LocalDate billingPeriod, LocalDate dueDate, String adjustmentReason) {}

  @PostMapping("/from-meter-reading")
  @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
  Object fromReading(@RequestBody FromReading b) {
    return s.createFromReading(Actor.current(), b.contractId(), b.billingPeriod(), b.dueDate(), b.adjustmentReason());
  }

  @GetMapping("/rent-quote") Object quote(@RequestParam(name="contract_id")UUID contract,@RequestParam LocalDate period){return s.rentQuote(Actor.current(),contract,period);}
  public record Revision(Long revision) {}

  public record Reverse(Long revision, String reason) {}

  public record Proof(UUID submissionKey, String note) {}

  public record Review(String state, String response) {}
  public record Adjustment(UUID itemId,UUID submissionKey,long delta,String reason,Long revision){}
  public record Refund(UUID itemId,UUID submissionKey,long amount,LocalDate refundedDate,String reference,Long revision){}
  @PostMapping("/{id}/adjustments") Object adjust(@PathVariable UUID id,@RequestBody Adjustment b){return s.adjust(Actor.current(),id,b.itemId(),b.submissionKey(),b.delta(),b.reason(),b.revision());}
  @PostMapping("/{id}/refunds") Object refund(@PathVariable UUID id,@RequestBody Refund b){return s.refund(Actor.current(),id,b.itemId(),b.submissionKey(),b.amount(),b.refundedDate(),b.reference(),b.revision());}

  @GetMapping("/report")
  Object report(@RequestParam LocalDate month) {
    return s.report(Actor.current(), month);
  }

  @GetMapping
  Object list(
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(name = "page_size", defaultValue = "20") int size,
      @RequestParam(required = false) LocalDate period,
      @RequestParam(required = false) String state,
      @RequestParam(required = false) String category) {
    return s.list(Actor.current(), page, size, period, state, category);
  }

  @GetMapping("/{id}")
  Object get(@PathVariable UUID id) {
    return s.view(id, Actor.current());
  }

  @PostMapping
  @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
  Object create(@RequestBody Create b) {
    return s.create(
        Actor.current(),
        b.contractId(),
        b.billingPeriod(),
        b.dueDate(),
        b.items(),
        b.adjustmentReason());
  }

  @PostMapping("/{id}/issue")
  Object issue(@PathVariable UUID id, @RequestBody Revision b) {
    return s.issue(Actor.current(), id, b.revision());
  }

  @PostMapping("/{id}/receipts")
  Object receive(@PathVariable UUID id, @RequestBody InvoiceService.Receipt b) {
    return s.receive(Actor.current(), id, b);
  }

  @PostMapping("/{id}/receipts/{receipt}/reverse")
  Object reverse(@PathVariable UUID id, @PathVariable UUID receipt, @RequestBody Reverse b) {
    return s.reverse(Actor.current(), id, receipt, b.reason(), b.revision());
  }

  @PostMapping("/{id}/proofs")
  Object proof(@PathVariable UUID id, @RequestBody Proof b) {
    return s.proof(Actor.current(), id, b.submissionKey(), b.note());
  }

  @PostMapping("/{id}/proofs/{proof}/review")
  Object review(@PathVariable UUID id, @PathVariable UUID proof, @RequestBody Review b) {
    return s.review(Actor.current(), id, proof, b.state(), b.response());
  }
}
