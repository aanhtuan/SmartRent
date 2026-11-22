package com.smartrent.aiintegration.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.LinkedHashMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Explicit opt-in metadata check; never generates content or selects a substitute model. */
@EnabledIfEnvironmentVariable(named = "SMARTRENT_LIVE_MODEL_CHECK", matches = "1")
class GeminiLiveAvailabilityTests {
  @Test
  void checksPinnedModelAvailabilityWithoutExposingCredentials() throws Exception {
    assertThat(System.getenv("SMARTRENT_DATA_MODE")).isEqualTo("synthetic");
    String key = System.getenv("GEMINI_API_KEY");
    assertThat(key != null && !key.isBlank()).isTrue();
    var request = HttpRequest.newBuilder(
            URI.create("https://generativelanguage.googleapis.com/v1beta/models/gemma-4-26b-a4b-it"))
        .timeout(Duration.ofSeconds(10)).header("x-goog-api-key", key).GET().build();
    var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
        .followRedirects(HttpClient.Redirect.NEVER).build();
    var report = new LinkedHashMap<String, Object>();
    report.put("model", "gemma-4-26b-a4b-it");
    report.put("checked_at", java.time.Instant.now().toString());
    report.put("automatic_retries", 0);
    int status = 0;
    try {
      var response = http.send(request, HttpResponse.BodyHandlers.ofString());
      status = response.statusCode();
      report.put("provider_http_status", status);
      var body = new ObjectMapper().readTree(response.body());
      if (status == 200) {
        report.put("available", body.path("name").asText().equals("models/gemma-4-26b-a4b-it"));
      } else {
        report.put("available", false);
        report.put("provider_error_status", body.path("error").path("status").asText());
      }
    } catch (Exception ex) {
      report.put("available", false);
      report.put("transport_error", ex.getClass().getSimpleName());
    }
    Path output = Path.of("..", ".local", "gemini-model-availability.json");
    Files.createDirectories(output.getParent());
    Files.writeString(output, new ObjectMapper().writerWithDefaultPrettyPrinter()
        .writeValueAsString(report) + "\n");
    assertThat(status).as("Pinned Gemini model metadata HTTP status").isEqualTo(200);
    assertThat(report.get("available")).isEqualTo(true);
  }
}
