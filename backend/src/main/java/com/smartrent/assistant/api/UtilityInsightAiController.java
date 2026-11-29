package com.smartrent.assistant.api;

import com.smartrent.aiintegration.application.AiProvider;
import com.smartrent.assistant.application.UtilityInsightAssistant;
import com.smartrent.identity.application.Actor;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!foundation-test")
public class UtilityInsightAiController {
  private final UtilityInsightAssistant assistant;

  public UtilityInsightAiController(UtilityInsightAssistant assistant) {
    this.assistant = assistant;
  }

  public record Preview(LocalDate billingPeriod) {}

  @PostMapping("/api/contracts/{contractId}/utility-insights/ai-preview")
  public AiProvider.UtilityAdvice preview(@PathVariable UUID contractId, @RequestBody Preview body) {
    return assistant.preview(Actor.current(), contractId, body.billingPeriod());
  }
}
