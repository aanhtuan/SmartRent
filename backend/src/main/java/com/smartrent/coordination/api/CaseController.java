package com.smartrent.coordination.api;

import com.smartrent.coordination.application.CaseService;
import com.smartrent.identity.application.Actor;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!foundation-test")
@RequestMapping("/api/cases/{type}/{id}")
public class CaseController {
  private final CaseService service;

  public CaseController(CaseService s) {
    service = s;
  }

  public record Message(UUID submissionKey, String body, Long revision) {}

  public record Appointment(
      UUID submissionKey, Instant startsAt, Instant endsAt, String note, Long revision) {}

  public record Response(String state, Long revision) {}

  @PostMapping("/read")
  void read(@PathVariable String type, @PathVariable UUID id, @RequestBody Response b) {
    service.markRead(Actor.current(), type, id, b.revision());
  }

  @GetMapping
  Object get(
      @PathVariable String type,
      @PathVariable UUID id,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(name = "page_size", defaultValue = "50") int size) {
    return service.view(Actor.current(), type, id, page, size);
  }

  @PostMapping("/messages")
  Object message(@PathVariable String type, @PathVariable UUID id, @RequestBody Message b) {
    return service.message(Actor.current(), type, id, b.submissionKey(), b.body(), b.revision());
  }

  @PostMapping("/appointments")
  Object propose(@PathVariable String type, @PathVariable UUID id, @RequestBody Appointment b) {
    return service.propose(
        Actor.current(),
        type,
        id,
        b.submissionKey(),
        b.startsAt(),
        b.endsAt(),
        b.note(),
        b.revision());
  }

  @PostMapping("/appointments/{appointment}/response")
  Object respond(
      @PathVariable String type,
      @PathVariable UUID id,
      @PathVariable UUID appointment,
      @RequestBody Response b) {
    return service.respond(Actor.current(), type, id, appointment, b.state(), b.revision());
  }
}
