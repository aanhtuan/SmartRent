package com.smartrent.contract.api;

import com.smartrent.contract.application.ContractOperationCommands;
import com.smartrent.contract.application.ContractOperations;
import com.smartrent.identity.application.Actor;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!foundation-test")
@RequestMapping("/api/contracts/{id}/operations")
public class ContractOperationsController {
  private final ContractOperations s;
  private final ContractOperationCommands commands;

  public ContractOperationsController(ContractOperations s, ContractOperationCommands commands) {
    this.s = s;
    this.commands = commands;
  }

  public record Renewal(
      LocalDate endDate, Long monthlyRent, Long depositAmount, UUID submissionKey) {}

  public record Revision(Long revision, UUID submissionKey) {}

  public record Execute(Long revision, String moneyReference, UUID submissionKey) {}

  public record Checkout(
      LocalDate checkoutDate,
      long refundAmount,
      long deductionAmount,
      String note,
      Long revision,
      UUID submissionKey) {}

  public record Response(Long revision, boolean accept, String response, UUID submissionKey) {}

  @GetMapping
  Object view(@PathVariable UUID id) {
    return s.view(Actor.current(), id);
  }

  @PostMapping("/renewal")
  Object renew(@PathVariable UUID id, @RequestBody Renewal b) {
    return commands.execute(
        Actor.current(),
        id,
        "renew",
        b.submissionKey(),
        Arrays.asList(b.toString()),
        () -> s.renew(Actor.current(), id, b.endDate(), b.monthlyRent(), b.depositAmount()));
  }

  @PostMapping("/renewal/confirm")
  Object confirm(@PathVariable UUID id, @RequestBody Revision b) {
    return commands.execute(
        Actor.current(),
        id,
        "confirmRenewal",
        b.submissionKey(),
        Arrays.asList(b.toString()),
        () -> s.confirmRenewal(Actor.current(), id, b.revision()));
  }

  @PostMapping("/renewal/apply")
  Object apply(@PathVariable UUID id, @RequestBody Execute b) {
    return commands.execute(
        Actor.current(),
        id,
        "applyRenewal",
        b.submissionKey(),
        Arrays.asList(b.toString()),
        () -> s.applyRenewal(Actor.current(), id, b.revision(), b.moneyReference()));
  }

  @PostMapping("/checkout")
  Object checkout(@PathVariable UUID id, @RequestBody Checkout b) {
    return commands.execute(
        Actor.current(),
        id,
        "proposeCheckout",
        b.submissionKey(),
        Arrays.asList(b.toString()),
        () ->
            s.proposeCheckout(
                Actor.current(),
                id,
                b.checkoutDate(),
                b.refundAmount(),
                b.deductionAmount(),
                b.note(),
                b.revision()));
  }

  @PostMapping("/checkout/withdraw")
  Object withdraw(@PathVariable UUID id, @RequestBody Revision b) {
    return commands.execute(
        Actor.current(), id, "withdrawCheckout", b.submissionKey(), Arrays.asList(b.toString()),
        () -> s.withdrawCheckout(Actor.current(), id, b.revision()));
  }

  @PostMapping("/checkout/respond")
  Object response(@PathVariable UUID id, @RequestBody Response b) {
    return commands.execute(
        Actor.current(),
        id,
        "respondCheckout",
        b.submissionKey(),
        Arrays.asList(b.toString()),
        () -> s.respondCheckout(Actor.current(), id, b.revision(), b.accept(), b.response()));
  }

  @PostMapping("/checkout/complete")
  Object complete(@PathVariable UUID id, @RequestBody Execute b) {
    return commands.execute(
        Actor.current(),
        id,
        "finishCheckout",
        b.submissionKey(),
        Arrays.asList(b.toString()),
        () -> s.finishCheckout(Actor.current(), id, b.revision(), b.moneyReference()));
  }
}
