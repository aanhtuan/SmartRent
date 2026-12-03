package com.smartrent.assistant.api;

import com.smartrent.assistant.application.WorkInboxAssistant;
import com.smartrent.identity.application.Actor;
import com.smartrent.shared.api.ApiFailure;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController @Profile("!foundation-test")
public class WorkInboxAiController {
  private final WorkInboxAssistant assistant;
  public WorkInboxAiController(WorkInboxAssistant assistant) { this.assistant=assistant; }
  @PostMapping("/api/work-inbox/ai-preview")
  Object preview(@RequestBody Map<String,Object> body) {
    if (!body.isEmpty()) throw ApiFailure.invalid();
    return assistant.preview(Actor.current());
  }
}
