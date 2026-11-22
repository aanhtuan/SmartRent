package com.smartrent.room.api;

import com.smartrent.identity.application.Actor;
import com.smartrent.room.application.RentalService;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

// Retired by the internal-only baseline; source retained for historical reference.
@Profile("!foundation-test")
public class RentalController {
  private final RentalService s;

  public RentalController(RentalService s) {
    this.s = s;
  }

  public record Decision(Long revision, String status, String response, Instant proposedAt) {}

  @GetMapping("/api/public/rooms")
  Object catalog(
      @RequestParam(required = false) String q,
      @RequestParam(name = "min_price", required = false) Long min,
      @RequestParam(name = "max_price", required = false) Long max,
      @RequestParam(name = "min_area", required = false) BigDecimal area,
      @RequestParam(name = "room_type", required = false) String type,
      @RequestParam(required = false) String amenity,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(name = "page_size", defaultValue = "20") int size) {
    return s.catalog(q, min, max, area, type, amenity, page, size);
  }

  @GetMapping("/api/public/rooms/{id}")
  Object detail(@PathVariable UUID id) {
    return s.detail(id);
  }

  @GetMapping("/api/rooms/{id}/listing")
  Object listing(@PathVariable UUID id) {
    return s.listing(Actor.current(), id);
  }

  @PutMapping("/api/rooms/{id}/listing")
  Object publish(@PathVariable UUID id, @RequestBody RentalService.Listing b) {
    return s.publish(Actor.current(), id, b);
  }

  @GetMapping("/api/rental-enquiries")
  Object enquiries(
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(name = "page_size", defaultValue = "20") int size) {
    return s.enquiries(Actor.current(), page, size);
  }

  @GetMapping("/api/rental-enquiries/{id}")
  Object get(@PathVariable UUID id) {
    return s.get(Actor.current(), id);
  }

  @PostMapping("/api/rental-enquiries")
  @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
  Object submit(@RequestBody RentalService.Enquiry b) {
    return s.submit(Actor.current(), b);
  }

  @PatchMapping("/api/rental-enquiries/{id}")
  Object decide(@PathVariable UUID id, @RequestBody Decision b) {
    return s.decide(Actor.current(), id, b.revision(), b.status(), b.response(), b.proposedAt());
  }
}
