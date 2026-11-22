package com.smartrent.coordination.api;

import com.smartrent.coordination.application.WorkInbox;
import com.smartrent.identity.application.Actor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!foundation-test")
public class WorkInboxController {
  private final WorkInbox s;

  public WorkInboxController(WorkInbox s) {
    this.s = s;
  }

  @GetMapping("/api/work-inbox")
  Object get(
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(name = "page_size", defaultValue = "20") int size) {
    return s.list(Actor.current(), page, size);
  }
}
