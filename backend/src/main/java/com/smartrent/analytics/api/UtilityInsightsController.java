package com.smartrent.analytics.api;

import com.smartrent.analytics.application.UtilityInsightsService;
import com.smartrent.identity.application.Actor;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!foundation-test")
@RequestMapping("/api/contracts/{contractId}/utility-insights")
public class UtilityInsightsController {
  private final UtilityInsightsService insights;

  public UtilityInsightsController(UtilityInsightsService insights) {
    this.insights = insights;
  }

  @GetMapping
  public UtilityInsightsService.Insights get(
      @PathVariable UUID contractId, @RequestParam(defaultValue="12") int months) {
    return insights.tenantInsights(Actor.current(), contractId, months);
  }
}
