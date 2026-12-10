package com.smartrent.assistant.api;

import com.smartrent.assistant.application.ContextAssistant;
import com.smartrent.identity.application.Actor;
import com.smartrent.shared.application.SyntheticRuntimePolicy;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!foundation-test")
public class ContextAiController {
  private final ContextAssistant ai;
  private final SyntheticRuntimePolicy policy;
  private final boolean providerEnabled;

  public ContextAiController(ContextAssistant a, SyntheticRuntimePolicy p,
      @org.springframework.beans.factory.annotation.Value("${SMARTRENT_GEMINI_ENABLED:false}") boolean enabled) {
    ai = a;
    policy = p;
    providerEnabled = enabled;
  }

  @org.springframework.beans.factory.annotation.Value("${SMARTRENT_RUNTIME_REVISION:unknown}")
  private String runtimeRevision="unknown";
  @org.springframework.beans.factory.annotation.Value("${SMARTRENT_RUNTIME_SOURCE_FINGERPRINT:unknown}")
  private String sourceFingerprint="unknown";

  public record Body(String purpose, String question) {}

  @GetMapping("/api/runtime-capabilities")
  Object capabilities() {
    return Map.of(
        "runtime_revision", runtimeRevision,
        "source_fingerprint", sourceFingerprint,
        "ai_enabled",
        policy.enabled() && providerEnabled,
        "data_mode",
        policy.dataMode(),
        "model",
        "gemma-4-26b-a4b-it");
  }

  @PostMapping("/api/cases/{type}/{id}/ai-preview")
  Object preview(@PathVariable String type, @PathVariable UUID id, @RequestBody Body b) {
    return ai.preview(Actor.current(), type, id, b.purpose(), b.question());
  }

  @GetMapping("/api/cases/{type}/{id}/ai-source")
  Object source(@PathVariable String type, @PathVariable UUID id) {
    return ai.sourceVersion(Actor.current(), type, id);
  }
}
