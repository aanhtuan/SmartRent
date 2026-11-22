package com.smartrent.contract.api;

import com.smartrent.contract.application.*;
import com.smartrent.contract.domain.Contract;
import com.smartrent.identity.application.Actor;
import com.smartrent.shared.api.PageResponse;
import java.time.LocalDate;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!foundation-test")
@RequestMapping("/api/contracts")
public class ContractController {
  private final ContractService service;
  private final ContractAccess access;
  private final ContractQueries queries;
  private final ContractOnboardingService onboarding;

  public ContractController(
      ContractService s,
      ContractAccess a,
      ContractQueries q,
      ContractOnboardingService onboarding) {
    this.onboarding = onboarding;
    service = s;
    access = a;
    queries = q;
  }

  public record Create(
      UUID tenantProfileId,
      UUID roomId,
      LocalDate startDate,
      LocalDate endDate,
      String status,
      Long monthlyRent,
      Long depositAmount, Integer paymentDay, String terms) {}

  public record Patch(LocalDate startDate, LocalDate endDate, String status) {}

  public record View(
      UUID id,
      UUID tenantProfileId,
      UUID roomId,
      LocalDate startDate,
      LocalDate endDate,
      String status,
      Long monthlyRent,
      Long depositAmount,
      String tenantSignature,
      java.time.Instant tenantSignedAt,
      String landlordSignature,
      java.time.Instant landlordSignedAt,
      java.time.Instant landlordHandoverAt,
      java.time.Instant tenantHandoverAt,
      java.time.Instant activationAt,
      boolean legacyActivation, Integer paymentDay, String terms) {}

  private View view(Contract c) {
    return new View(
        c.id,
        c.tenantProfileId,
        c.roomId,
        c.startDate,
        c.endDate,
        queries.status(c),
        c.monthlyRent,
        c.depositAmount,
        c.tenantSignature,
        c.tenantSignedAt,
        c.landlordSignature,
        c.landlordSignedAt,
        c.landlordHandoverAt,
        c.tenantHandoverAt,
        c.activationAt,
        c.legacyActivation,c.paymentDay,c.terms);
  }

  @GetMapping
  Object list(
      @RequestParam(name = "room_id", required = false) UUID room,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(name = "page_size", defaultValue = "20") int size) {
    var p = service.list(Actor.current(), room, status, page, size);
    return new PageResponse<>(p.items().stream().map(this::view).toList(), page, size);
  }

  @PostMapping
  @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
  Object create(@RequestBody Create b) {
    return view(
        service.create(
            Actor.current(),
            b.tenantProfileId(),
            b.roomId(),
            b.startDate(),
            b.endDate(),
            b.status(),
            b.monthlyRent(),
            b.depositAmount(),b.paymentDay(),b.terms()));
  }

  @GetMapping("/{id}")
  Object get(@PathVariable UUID id) {
    return view(access.visible(id, Actor.current()));
  }

  @PatchMapping("/{id}")
  Object patch(@PathVariable UUID id, @RequestBody Patch b) {
    return view(service.update(Actor.current(), id, b.startDate(), b.endDate(), b.status()));
  }

  public record ActionBody(String action) {}

  @PostMapping("/{id}/lifecycle")
  Object lifecycle(@PathVariable UUID id, @RequestBody ActionBody b) {
    return view(onboarding.action(Actor.current(), id, b.action()));
  }

  public record SignBody(String signature) {}

  @PostMapping("/{id}/sign")
  Object sign(@PathVariable UUID id, @RequestBody SignBody b) {
    return view(service.sign(Actor.current(), id, b.signature()));
  }
}
