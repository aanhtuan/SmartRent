package com.smartrent.aiintegration.persistence;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.*;
import com.smartrent.aiintegration.application.*;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.*;

class GeminiAdapterContractTests {
  private HttpServer server;
  private RestGeminiAdapter adapter;
  private final ObjectMapper json = new ObjectMapper();
  private String output;
  private int status;
  private String requestBody;
  private String key;
  private long delayMillis;
  private final java.util.concurrent.atomic.AtomicInteger requests =
      new java.util.concurrent.atomic.AtomicInteger();

  @BeforeEach
  void start() throws Exception {
    status = 200;
    output = "";
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/models/",
        exchange -> {
          requests.incrementAndGet();
          if (delayMillis > 0) {
            try {
              Thread.sleep(delayMillis);
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
            }
          }
          requestBody =
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
          key = exchange.getRequestHeaders().getFirst("x-goog-api-key");
          byte[] body = output.getBytes(StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(status, body.length);
          try (var out = exchange.getResponseBody()) {
            out.write(body);
          }
        });
    server.start();
    adapter =
        new RestGeminiAdapter(
            json, URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/models/"));
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private void frame(String text) throws Exception {
    output =
        json.writeValueAsString(
            Map.of(
                "candidates",
                List.of(
                    Map.of(
                        "finishReason",
                        "STOP",
                        "content",
                        Map.of("parts", List.of(Map.of("text", text)))))));
  }

  @Test
  void utilityAdviceRequiresExactStructureTypesAndBounds() throws Exception {
    frame("{\"summary\":\"Cần đối chiếu chỉ số\",\"possible_causes\":[],\"checks\":[\"Kiểm tra vòi nước\"],\"saving_tips\":[],\"evidence_periods\":[\"2026-05-01\"],\"requires_more_information\":false}");
    assertThat(adapter.utilityAdvice("{}").checks()).containsExactly("Kiểm tra vòi nước");
    assertThat(json.readTree(requestBody).has("tools")).isFalse();
    frame("{\"summary\":\"Summary\",\"possible_causes\":[],\"checks\":[3],\"saving_tips\":[],\"evidence_periods\":[\"2026-05-01\"],\"requires_more_information\":false}");
    assertThatThrownBy(()->adapter.utilityAdvice("{}")).isInstanceOf(AiInvalid.class);
    frame("{\"summary\":\"Summary\",\"possible_causes\":[],\"checks\":[],\"saving_tips\":[],\"evidence_periods\":[\"2026-05-01\"],\"requires_more_information\":false,\"execute\":true}");
    assertThatThrownBy(()->adapter.utilityAdvice("{}")).isInstanceOf(AiInvalid.class);
    status=503;
    assertThatThrownBy(()->adapter.utilityAdvice("{}")).isInstanceOf(AiUnavailable.class);
    assertThat(requests.get()).isEqualTo(4);
  }

  @Test
  void sendsStructuredSchemaWithoutToolsAndValidatesOutput() throws Exception {
    frame(
        "{\"category\":\"PLUMBING\",\"priority\":\"HIGH\",\"summary\":\"Rò rỉ"
            + " nước\",\"missing_information\":[],\"confidence\":0.8}");
    var result = adapter.classify("Vòi nước rò");
    assertThat(result.category()).isEqualTo("PLUMBING");
    var sent = json.readTree(requestBody);
    assertThat(sent.has("tools")).isFalse();
    assertThat(sent.path("generationConfig").path("responseMimeType").asText())
        .isEqualTo("application/json");
    assertThat(sent.path("generationConfig").path("thinkingConfig").path("thinkingLevel").asText())
        .isEqualTo("MINIMAL");
    assertThat(key).isEqualTo("synthetic-test-key");
  }

  @Test
  void rejectsMissingFieldAndWrongTypes() throws Exception {
    frame(
        "{\"category\":\"PLUMBING\",\"priority\":\"HIGH\",\"summary\":\"summary\",\"missing_information\":[],\"confidence\":\"0.8\"}");
    assertThatThrownBy(() -> adapter.classify("description")).isInstanceOf(AiInvalid.class);
  }

  @Test
  void rejectsMalformedJsonAndProviderRefusal() {
    output = "not json";
    assertThatThrownBy(() -> adapter.classify("description")).isInstanceOf(AiInvalid.class);
    output = "{\"candidates\":[]}";
    assertThatThrownBy(() -> adapter.classify("description")).isInstanceOf(AiInvalid.class);
  }

  @Test
  void quotaStartsCooldownWithoutRetrying() {
    status = 429;
    output = "unavailable";
    assertThatThrownBy(() -> adapter.classify("description")).isInstanceOf(AiUnavailable.class);
    assertThat(requests.get()).isEqualTo(1);
    assertThatThrownBy(() -> adapter.classify("same or another description"))
        .isInstanceOf(AiUnavailable.class);
    assertThat(requests.get()).isEqualTo(1);
  }

  @Test
  void oversizeBodiesFailSafely() {
    status = 200;
    output = "x".repeat(70000);
    assertThatThrownBy(() -> adapter.classify("description")).isInstanceOf(AiUnavailable.class);
  }

  @Test
  void validatesAssistantBooleanAndAnswer() throws Exception {
    frame("{\"answer\":\"Cần thêm thông tin\",\"requires_more_information\":true}");
    assertThat(adapter.answer("question", "{}").requiresMoreInformation()).isTrue();
    frame("{\"answer\":\"answer\",\"requires_more_information\":\"yes\"}");
    assertThatThrownBy(() -> adapter.answer("question", "{}")).isInstanceOf(AiInvalid.class);
  }

  @Test
  void disabledProviderDoesNotContactAnyEndpoint() {
    var disabled = new RestGeminiAdapter(json, false, "", "");
    assertThatThrownBy(() -> disabled.classify("synthetic description"))
        .isInstanceOf(AiUnavailable.class);
    assertThat(requestBody).isNull();
  }

  @Test
  void providerDeadlineIsBounded() {
    delayMillis = 11000;
    output = "{}";
    long started = System.nanoTime();
    assertThatThrownBy(() -> adapter.classify("synthetic description"))
        .isInstanceOf(AiUnavailable.class);
    assertThat(java.time.Duration.ofNanos(System.nanoTime() - started).toSeconds()).isLessThan(13);
  }

  @Test
  void validatesGroundedAdviceAndRejectsUnstructuredFinancialClaims() throws Exception {
    frame(
        "{\"intent\":\"REVIEW_INVOICE\",\"message_ids\":[],\"contract_quotes\":[],\"requires_more_information\":false}");
    var valid = new LinkedHashMap<String,Object>();
    valid.put("intent","REVIEW_INVOICE");valid.put("message_ids",List.of());valid.put("contract_quotes",List.of());
    valid.put("requires_more_information",false);valid.put("summary","Đối chiếu {{fact:invoice.total}}.");
    valid.put("draft_reply","Xin làm rõ khoản phí.");valid.put("missing_information",List.of());
    valid.put("next_steps",List.of("Mở hồ sơ gốc."));valid.put("fact_ids",List.of("invoice.total"));
    frame(json.writeValueAsString(valid));
    assertThat(adapter.advice("Giải thích hóa đơn", "{}").summary()).contains("{{fact:invoice.total}}");
    var sent = json.readTree(requestBody);
    assertThat(sent.has("tools")).isFalse();
    assertThat(sent.path("generationConfig").path("responseJsonSchema").path("required").size()).isEqualTo(9);
    valid.put("execute",true);frame(json.writeValueAsString(valid));
    assertThatThrownBy(() -> adapter.advice("Giải thích", "{}")).isInstanceOf(AiInvalid.class);
    frame(
        "{\"intent\":\"CONFIRM_PAYMENT\",\"message_ids\":[],\"contract_quotes\":[],\"requires_more_information\":false}");
    assertThatThrownBy(() -> adapter.advice("Xác nhận tiền", "{}")).isInstanceOf(AiInvalid.class);
  }
}
