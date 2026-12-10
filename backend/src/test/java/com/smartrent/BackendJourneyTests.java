package com.smartrent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.*;
import com.smartrent.identity.application.DevelopmentAccount;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.test.context.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.utility.*;

@org.springframework.context.annotation.Import(BackendJourneyTests.Fakes.class)
@Testcontainers
@ActiveProfiles("test")
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "smartrent.dev-accounts.enabled=true",
      "SMARTRENT_DEV_ASSIGNMENTS_ENABLED=true",
      "SMARTRENT_CORS_ORIGINS=http://localhost:5173"
    })
class BackendJourneyTests {
  private static final String MIGRATION_PASSWORD = UUID.randomUUID().toString();
  private static final String APP_PASSWORD = UUID.randomUUID().toString();
  private static final EnumMap<DevelopmentAccount, String> PASSWORDS = passwords();

  @org.junit.jupiter.api.io.TempDir
  static Path mediaDirectory;

  @Container
  static final PostgreSQLContainer<?> POSTGRES =
      new PostgreSQLContainer<>(
              DockerImageName.parse(
                      "postgres:17.11-bookworm@sha256:3645570cccdfa447589da9f57dd740faa29b30938e861289a5574b6ca6b03826")
                  .asCompatibleSubstituteFor("postgres"));

  static {
    POSTGRES.withDatabaseName("smartrent_provisioning_test")
          .withUsername("smartrent_admin")
          .withPassword(UUID.randomUUID().toString())
          .withEnv("DB_MIGRATION_PASSWORD", MIGRATION_PASSWORD)
          .withEnv("DB_PASSWORD", APP_PASSWORD)
          .withCopyFileToContainer(
              MountableFile.forHostPath(
                  Path.of("..", "infra", "postgres", "01-roles.sh").toAbsolutePath()),
              "/docker-entrypoint-initdb.d/01-roles.sh");
  }

  @DynamicPropertySource
  static void databaseProperties(DynamicPropertyRegistry registry) {
    com.smartrent.TestJwtKeys.configure(registry);
    registry.add("SMARTRENT_UPLOAD_DIR", () -> mediaDirectory.toString());
    registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
    registry.add("spring.datasource.username", () -> "smartrent_app");
    registry.add("spring.datasource.password", () -> APP_PASSWORD);
    registry.add("spring.flyway.url", POSTGRES::getJdbcUrl);
    registry.add("spring.flyway.user", () -> "smartrent_migrator");
    registry.add("spring.flyway.password", () -> MIGRATION_PASSWORD);
    registry.add("spring.flyway.placeholders.applicationRole", () -> "smartrent_app");
    PASSWORDS.forEach((slot, value) -> registry.add(slot.passwordVariable(), () -> value));
  }

  @Autowired TestRestTemplate http;
  @Autowired ObjectMapper json;

  @Autowired com.smartrent.notification.application.NotificationStreamService streams;

  @Test
  @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
  void resetSseConnectionsReleaseEmittersWithoutSerializationOrContainerLeaks(
      org.springframework.boot.test.system.CapturedOutput output) throws Exception {
    var token = login(DevelopmentAccount.LANDLORD_ONE);
    var user = UUID.fromString(success(HttpMethod.GET,"/api/users/me",null,token,200).path("id").asText());
    var origin = java.net.URI.create(http.getRootUri());
    for (int attempt = 0; attempt < 3; attempt++) {
      try (var socket = new java.net.Socket(origin.getHost(), origin.getPort())) {
        socket.setSoTimeout(3000);
        socket.setSoLinger(true, 0); // RST emulates a lost browser/mobile connection.
        socket.getOutputStream().write(("GET /api/notifications/stream HTTP/1.1\r\nHost: localhost\r\nAuthorization: Bearer "
            + token + "\r\nAccept: text/event-stream\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        socket.getOutputStream().flush();
        var reader = new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream()));
        assertThat(reader.readLine()).contains("200");
        String line;
        while ((line = reader.readLine()) != null && !(line.startsWith("event:") && line.contains("connected"))) { /* HTTP chunks may split the data field. */ }
        assertThat(line).contains("connected");
      }
      long deadline = System.nanoTime() + java.time.Duration.ofSeconds(3).toNanos();
      while (streams.getActiveEmitterCount(user) != 0 && System.nanoTime() < deadline) {
        streams.broadcast(user,Map.of("type","probe","message","synthetic disconnect probe"));
        Thread.sleep(25);
      }
      assertThat(streams.getActiveEmitterCount(user)).isZero();
      assertThat(call(HttpMethod.GET,"/api/users/me",null,token).getStatusCode().value()).isEqualTo(200);
    }
    assertThat(output.getAll()).doesNotContain("HttpMessageNotWritableException", "RecycleRequiredException");
  }

  private static EnumMap<DevelopmentAccount, String> passwords() {
    var p = new EnumMap<DevelopmentAccount, String>(DevelopmentAccount.class);
    for (var s : DevelopmentAccount.values()) p.put(s, UUID.randomUUID().toString());
    return p;
  }

  // Reuse valid test-session tokens so unrelated journeys do not exhaust the real IP limit.
  private static final Map<DevelopmentAccount,String> LOGIN_TOKENS = new java.util.concurrent.ConcurrentHashMap<>();
  private String login(DevelopmentAccount slot) throws Exception {
    if(LOGIN_TOKENS.containsKey(slot)) return LOGIN_TOKENS.get(slot);
    var response =
        http.postForEntity(
            "/api/auth/login",
            Map.of("email", slot.email(), "password", PASSWORDS.get(slot)),
            String.class);
    assertThat(response.getStatusCode().value()).isEqualTo(200);
    assertThat(response.getHeaders().get("Set-Cookie")).isNull();
    var body = json.readTree(response.getBody());
    assertThat(body.path("token_type").asText()).isEqualTo("Bearer");
    var token=body.path("access_token").asText();
    LOGIN_TOKENS.put(slot,token);
    return token;
  }

  private ResponseEntity<String> call(HttpMethod method, String path, Object body, String token) {
    var headers = new HttpHeaders();
    headers.setBearerAuth(token);
    headers.setContentType(MediaType.APPLICATION_JSON);
    return http.exchange(path, method, new HttpEntity<>(body, headers), String.class);
  }

  @Test
  void internalScopeBlocksPublicRegistrationMarketplaceAndAi() throws Exception {
    var owner = login(DevelopmentAccount.LANDLORD_ONE);
    var tenant = login(DevelopmentAccount.TENANT_ONE);
    for (String path : List.of("/api/auth/register", "/api/auth/forgot-password", "/api/auth/reset-password",
        "/api/rental-enquiries", "/api/users/me/intake-code", "/api/tenant-profiles/intake",
        "/api/ai-assistant/messages", "/api/maintenance-requests/preview",
        "/api/maintenance-requests/" + UUID.randomUUID() + "/classify")) {
      assertThat(http.postForEntity(path, Map.of(), String.class).getStatusCode().value()).isEqualTo(401);
      assertThat(call(HttpMethod.POST, path, Map.of(), owner).getStatusCode().value()).isEqualTo(403);
      assertThat(call(HttpMethod.POST, path, Map.of(), tenant).getStatusCode().value()).isEqualTo(403);
    }
    for (String path : List.of("/api/public/rooms", "/api/public/rooms/" + UUID.randomUUID(), "/api/rooms/" + UUID.randomUUID() + "/listing")) {
      assertThat(http.getForEntity(path, String.class).getStatusCode().value()).isEqualTo(401);
      assertThat(call(HttpMethod.GET, path, null, owner).getStatusCode().value()).isEqualTo(403);
    }
  }

  @Test
  void landlordProvisionsTenantAtomicallyWithIsolation() throws Exception {
    var owner = login(DevelopmentAccount.LANDLORD_ONE);
    var other = login(DevelopmentAccount.LANDLORD_TWO);
    var tenant = login(DevelopmentAccount.TENANT_ONE);
    String email = "internal-" + UUID.randomUUID() + "@smartrent.test";
    String password = UUID.randomUUID().toString();
    var request = Map.of("email", email, "password", password, "full_name", "Synthetic internal tenant");
    String route = "/api/tenant-profiles/provision";
    assertThat(http.postForEntity(route, request, String.class).getStatusCode().value()).isEqualTo(401);
    assertThat(call(HttpMethod.POST, route, request, tenant).getStatusCode().value()).isEqualTo(403);
    var invalid = new HashMap<String,Object>(request);
    invalid.put("full_name", "");
    assertThat(call(HttpMethod.POST, route, invalid, owner).getStatusCode().value()).isEqualTo(400);
    var created = call(HttpMethod.POST, route, request, owner);
    assertThat(created.getStatusCode().value()).isEqualTo(201);
    assertThat(created.getBody()).doesNotContain(password, "password_hash", "access_token");
    String id = json.readTree(created.getBody()).path("id").asText();
    assertThat(call(HttpMethod.GET, "/api/tenant-profiles/" + id, null, other).getStatusCode().value()).isEqualTo(404);
    assertThat(call(HttpMethod.POST, route, request, owner).getStatusCode().value()).isEqualTo(409);
    var privileged = new HashMap<String,Object>(request);
    privileged.put("role", "LANDLORD");
    assertThat(call(HttpMethod.POST, route, privileged, owner).getStatusCode().value()).isEqualTo(400);
    var signedIn = http.postForEntity("/api/auth/login", Map.of("email", email, "password", password), String.class);
    assertThat(signedIn.getStatusCode().value()).isEqualTo(200);
    assertThat(json.readTree(signedIn.getBody()).path("user").path("role").asText()).isEqualTo("TENANT");
  }

  @Test
  void authenticationSmoke() throws Exception {
    var token = login(DevelopmentAccount.LANDLORD_ONE);
    var me = call(HttpMethod.GET, "/api/users/me", null, token);
    assertThat(me.getStatusCode().value()).isEqualTo(200);
    var node = json.readTree(me.getBody());
    assertThat(node.path("role").asText()).isEqualTo("LANDLORD");
    assertThat(node.has("password_hash")).isFalse();
    assertThat(http.getForEntity("/api/users/me", String.class).getStatusCode().value())
        .isEqualTo(401);
    assertThat(
            http.postForEntity(
                    "/api/auth/login",
                    Map.of(
                        "email",
                        DevelopmentAccount.TENANT_ONE.email(),
                        "password",
                        UUID.randomUUID().toString()),
                    String.class)
                .getStatusCode()
                .value())
        .isEqualTo(401);
  }

  @Test
  void propertyRoomSmoke() throws Exception {
    var owner = login(DevelopmentAccount.LANDLORD_ONE);
    var other = login(DevelopmentAccount.LANDLORD_TWO);
    var tenant = login(DevelopmentAccount.TENANT_ONE);
    var created =
        call(
            HttpMethod.POST,
            "/api/properties",
            Map.of("name", "Synthetic building", "address", "Synthetic address"),
            owner);
    assertThat(created.getStatusCode().value()).isEqualTo(201);
    String id = json.readTree(created.getBody()).path("id").asText();
    assertThat(call(HttpMethod.GET, "/api/properties/" + id, null, other).getStatusCode().value())
        .isEqualTo(404);
    assertThat(call(HttpMethod.GET, "/api/properties", null, tenant).getStatusCode().value())
        .isEqualTo(403);
    var room =
        call(
            HttpMethod.POST,
            "/api/properties/" + id + "/rooms",
            Map.of("room_code", "A-01"),
            owner);
    assertThat(room.getStatusCode().value()).isEqualTo(201);
    assertThat(
            call(
                    HttpMethod.POST,
                    "/api/properties/" + id + "/rooms",
                    Map.of("room_code", "A-01"),
                    owner)
                .getStatusCode()
                .value())
        .isEqualTo(409);
    assertThat(
            call(HttpMethod.GET, "/api/properties/" + id + "/rooms", null, owner)
                .getStatusCode()
                .value())
        .isEqualTo(200);
    String roomId = json.readTree(room.getBody()).path("id").asText();
    success(HttpMethod.DELETE, "/api/rooms/" + roomId, null, owner, 204);
    assertThat(
            success(HttpMethod.GET, "/api/rooms/" + roomId, null, owner, 200)
                .path("status")
                .asText())
        .isEqualTo("INACTIVE");
  }

  private JsonNode success(HttpMethod method, String path, Object body, String token, int expected)
      throws Exception {
    var r = call(method, path, body, token);
    assertThat(r.getStatusCode().value()).as("HTTP %s %s", method, path).isEqualTo(expected);
    var result=r.getBody() == null ? json.createObjectNode() : json.readTree(r.getBody());
    // Existing downstream journeys explicitly exercise retained pre-revision ACTIVE records.
    // New activation-gate tests below use call() directly and never this legacy-fixture path.
    if(method==HttpMethod.POST && path.equals("/api/contracts") && expected==201){
      markLegacyActive(result.path("id").asText());
      result=json.readTree(call(HttpMethod.GET,"/api/contracts/"+result.path("id").asText(),null,token).getBody());
    }
    return result;
  }

  @Test
  void coreRentalJourney() throws Exception {
    var owner = login(DevelopmentAccount.LANDLORD_ONE);
    var other = login(DevelopmentAccount.LANDLORD_TWO);
    var tenant = login(DevelopmentAccount.TENANT_ONE);
    var unrelatedTenant = login(DevelopmentAccount.TENANT_TWO);
    String user = success(HttpMethod.GET, "/api/users/me", null, tenant, 200).path("id").asText();
    var profile =
        success(
            HttpMethod.POST,
            "/api/tenant-profiles",
            Map.of("user_id", user, "full_name", "Synthetic Tenant"),
            owner,
            201);
    String profileId = profile.path("id").asText();
    success(HttpMethod.GET, "/api/tenant-profiles/" + profileId, null, other, 404);
    String prop =
        success(
                HttpMethod.POST,
                "/api/properties",
                Map.of("name", "Rental journey", "address", "Synthetic"),
                owner,
                201)
            .path("id")
            .asText();
    String room =
        success(
                HttpMethod.POST,
                "/api/properties/" + prop + "/rooms",
                Map.of("room_code", "Journey-01"),
                owner,
                201)
            .path("id")
            .asText();
    var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
    var input =
        Map.of(
            "tenant_profile_id",
            profileId,
            "room_id",
            room,
            "start_date",
            today.toString(),
            "end_date",
            today.plusMonths(2).toString());
    String contract =
        success(HttpMethod.POST, "/api/contracts", input, owner, 201).path("id").asText();
    success(HttpMethod.POST, "/api/contracts", input, owner, 409);
    success(HttpMethod.GET, "/api/contracts/" + contract, null, tenant, 200);
    success(HttpMethod.GET, "/api/contracts/" + contract, null, other, 404);
    success(HttpMethod.GET, "/api/contracts/" + contract, null, unrelatedTenant, 404);
    success(HttpMethod.DELETE, "/api/rooms/" + room, null, owner, 422);
    assertThat(
            success(HttpMethod.GET, "/api/rooms/" + room, null, tenant, 200)
                .path("status")
                .asText())
        .isEqualTo("OCCUPIED");
    String bill =
        success(
                HttpMethod.POST,
                "/api/payments",
                Map.of(
                    "contract_id",
                    contract,
                    "billing_period",
                    today.withDayOfMonth(1).toString(),
                    "due_date",
                    today.plusDays(5).toString(),
                    "amount",
                    1500000),
                owner,
                201)
            .path("id")
            .asText();
    success(HttpMethod.GET, "/api/payments/" + bill, null, tenant, 200);
    success(HttpMethod.GET, "/api/payments/" + bill, null, other, 404);
    success(HttpMethod.GET, "/api/payments/" + bill, null, unrelatedTenant, 404);
    success(HttpMethod.PATCH, "/api/payments/" + bill, Map.of("status", "PAID"), owner, 200);
    success(HttpMethod.PATCH, "/api/payments/" + bill, Map.of("amount", 1), owner, 422);
    success(HttpMethod.GET, "/api/contracts?room_id=" + room + "&status=ACTIVE", null, tenant, 200);
    success(
        HttpMethod.GET, "/api/payments?contract_id=" + contract + "&status=PAID", null, owner, 200);
    success(
        HttpMethod.PATCH,
        "/api/tenant-profiles/" + profileId,
        Map.of("full_name", "Synthetic Updated"),
        tenant,
        200);
    success(
        HttpMethod.PATCH,
        "/api/properties/" + prop,
        Map.of("name", "Updated building"),
        owner,
        200);
    success(HttpMethod.PATCH, "/api/rooms/" + room, Map.of("room_code", "Updated-01"), owner, 200);
    String key = UUID.randomUUID().toString();
    var manual =
        Map.of("room_id", room, "original_description", "Vòi nước bị rò rỉ", "submission_key", key);
    int calls = fake.calls;
    String request =
        success(HttpMethod.POST, "/api/maintenance-requests", manual, tenant, 201)
            .path("id")
            .asText();
    assertThat(fake.calls).isEqualTo(calls);
    assertThat(
            success(HttpMethod.POST, "/api/maintenance-requests", manual, tenant, 200)
                .path("id")
                .asText())
        .isEqualTo(request);
    success(
        HttpMethod.POST,
        "/api/maintenance-requests",
        Map.of("room_id", room, "original_description", "Changed input", "submission_key", key),
        tenant,
        409);
    success(HttpMethod.GET, "/api/maintenance-requests/" + request, null, other, 404);
    success(HttpMethod.GET, "/api/maintenance-requests/" + request, null, unrelatedTenant, 404);
    var historyBeforeWorkLogs =
        success(HttpMethod.GET, "/api/maintenance-requests/" + request + "/history", null, tenant, 200);
    var workLog =
        success(
            HttpMethod.POST,
            "/api/maintenance-requests/" + request + "/work-logs",
            Map.of(
                "performed_by", "Synthetic repair technician",
                "work_description", "Thay vòi nước bị rò."),
            owner,
            201);
    String workLogId = workLog.path("id").asText();
    UUID recordedByUserId =
        UUID.fromString(
            success(HttpMethod.GET, "/api/users/me", null, owner, 200).path("id").asText());
    try (var connection = app();
        var statement =
            connection.prepareStatement(
                "SELECT recorded_by_user_id FROM maintenance_work_logs WHERE id=?")) {
      statement.setObject(1, UUID.fromString(workLogId));
      try (var rows = statement.executeQuery()) {
        assertThat(rows.next()).isTrue();
        assertThat(rows.getObject(1, UUID.class)).isEqualTo(recordedByUserId);
      }
    }
    assertThat(workLog.has("recorded_by_user_id")).isFalse();
    success(
        HttpMethod.GET,
        "/api/maintenance-requests/" + request + "/work-logs",
        null,
        unrelatedTenant,
        404);
    success(
        HttpMethod.GET,
        "/api/maintenance-requests/" + request + "/work-logs?page_size=101",
        null,
        tenant,
        400);
    success(
        HttpMethod.POST,
        "/api/maintenance-requests/" + request + "/work-logs",
        Map.of("performed_by", "x".repeat(201), "work_description", "Invalid performer length."),
        owner,
        400);

    success(
        HttpMethod.POST,
        "/api/maintenance-requests/" + request + "/work-logs",
        Map.of(
            "performed_by", "Synthetic electrician",
            "work_description", "Kiểm tra lại hệ thống điện."),
        owner,
        201);
    assertThat(
            success(
                    HttpMethod.GET,
                    "/api/maintenance-requests/" + request + "/work-logs?page_size=1",
                    null,
                    tenant,
                    200)
                .path("items")
                .size())
        .isEqualTo(1);
    assertThat(
            success(
                    HttpMethod.GET,
                    "/api/maintenance-requests/" + request + "/work-logs?page=2&page_size=1",
                    null,
                    tenant,
                    200)
                .path("items")
                .size())
        .isEqualTo(1);
    success(
        HttpMethod.POST,
        "/api/maintenance-requests/" + request + "/work-logs",
        Map.of("performed_by", "Tenant", "work_description", "Attempted entry."),
        tenant,
        403);
    success(
        HttpMethod.GET, "/api/maintenance-requests/" + request + "/work-logs", null, other, 404);
    success(
        HttpMethod.POST,
        "/api/maintenance-requests/" + request + "/work-logs",
        Map.of("performed_by", "Other landlord", "work_description", "Attempted entry."),
        other,
        404);
    success(
        HttpMethod.POST,
        "/api/maintenance-requests/" + request + "/work-logs",
        Map.of("performed_by", " ", "work_description", "Invalid performer."),
        owner,
        400);
    success(
        HttpMethod.POST,
        "/api/maintenance-requests/" + request + "/work-logs",
        Map.of(
            "performed_by",
            "Untrusted author",
            "work_description",
            "Attempted author assignment.",
            "recorded_by_user_id",
            UUID.randomUUID().toString()),
        owner,
        400);
    try (var connection = app();
        var statement = connection.createStatement()) {
      assertThatThrownBy(
              () ->
                  statement.executeUpdate(
                      "UPDATE maintenance_work_logs SET performed_by='changed' WHERE id='"
                          + workLog.path("id").asText()
                          + "'"))
          .isInstanceOf(java.sql.SQLException.class);
    }
    assertThat(
            success(HttpMethod.GET, "/api/maintenance-requests/" + request + "/history", null, tenant, 200))
        .isEqualTo(historyBeforeWorkLogs);
    success(
        HttpMethod.PATCH,
        "/api/maintenance-requests/" + request + "/status",
        Map.of("status", "PROCESSING"),
        tenant,
        403);
    success(
        HttpMethod.PATCH,
        "/api/maintenance-requests/" + request + "/status",
        Map.of("status", "PROCESSING"),
        owner,
        200);
    success(
        HttpMethod.PATCH,
        "/api/maintenance-requests/" + request + "/status",
        Map.of("status", "AWAITING_CONFIRMATION", "completion_note", "Đã thay vòi nước", "revision", 1),
        owner,
        200);
    success(HttpMethod.PATCH,"/api/maintenance-requests/"+request+"/status",Map.of("status","COMPLETED","revision",2),tenant,200);
    success(
        HttpMethod.PATCH,
        "/api/maintenance-requests/" + request + "/status",
        Map.of("status", "PROCESSING"),
        owner,
        422);
    var notices =
        success(HttpMethod.GET, "/api/notifications?unread=true", null, owner, 200).path("items");
    assertThat(notices.size()).isGreaterThan(0);
    String notice = notices.get(0).path("id").asText();
    success(HttpMethod.GET, "/api/notifications/" + notice, null, tenant, 404);
    success(HttpMethod.GET, "/api/notifications/" + notice, null, owner, 200);
    success(HttpMethod.PATCH, "/api/notifications/" + notice, Map.of("read", true), owner, 200);
    success(HttpMethod.PATCH, "/api/notifications/" + notice, Map.of("read", false), owner, 200);
    settleLegacyContract(owner,tenant,room,contract,today);
    success(HttpMethod.GET, "/api/contracts?room_id=" + room, null, tenant, 200);
    success(
        HttpMethod.GET,
        "/api/maintenance-requests/" + request + "/work-logs",
        null,
        tenant,
        200);
    success(HttpMethod.GET, "/api/rooms/" + room, null, tenant, 404);
    success(HttpMethod.POST, "/api/maintenance-requests", manual, tenant, 200);
    success(
        HttpMethod.POST,
        "/api/maintenance-requests",
        Map.of(
            "room_id",
            room,
            "original_description",
            "New after termination",
            "submission_key",
            UUID.randomUUID()),
        tenant,
        422);
  }

  @org.springframework.boot.test.context.TestConfiguration
  static class Fakes {
    @org.springframework.context.annotation.Bean
    @org.springframework.context.annotation.Primary
    FakeAi fakeAi() {
      return new FakeAi();
    }
  }

  static class FakeAi implements com.smartrent.aiintegration.application.AiProvider {
    String description, context;
    int calls;

    public com.smartrent.aiintegration.domain.Classification classify(String text) {
      assertThat(
              org.springframework.transaction.support.TransactionSynchronizationManager
                  .isActualTransactionActive())
          .isFalse();
      description = text;
      calls++;
      if (text.contains("FAIL_PROVIDER"))
        throw new com.smartrent.aiintegration.application.AiUnavailable();
      if (text.contains("INVALID_PROVIDER"))
        throw new com.smartrent.aiintegration.application.AiInvalid();
      return new com.smartrent.aiintegration.domain.Classification(
          "PLUMBING",
          "MEDIUM",
          "Cần kiểm tra hệ thống nước",
          text.contains("MISSING_DETAILS") ? List.of("Vị trí rò rỉ?") : List.of(),
          0.8);
    }

    public Answer answer(String q, String ctx) {
      context = ctx;
      return new Answer(
          "Theo dữ liệu được cung cấp, hãy kiểm tra thông tin hợp đồng và yêu cầu bảo trì.", false);
    }
  }

  @Autowired FakeAi fake;

  @Test
  void savedMeterSnapshotsCreateScopedItemizedInvoiceDrafts() throws Exception {
    var f=fixture();var month=java.time.LocalDate.now().withDayOfMonth(1);
    String property=success(HttpMethod.GET,"/api/rooms/"+f.room(),null,f.owner(),200).path("property_id").asText();
    String contract=success(HttpMethod.POST,"/api/contracts",Map.of("room_id",f.room(),"tenant_profile_id",f.profile(),"start_date",month.toString(),"end_date",month.plusMonths(2).minusDays(1).toString(),"monthly_rent",2500000),f.owner(),201).path("id").asText();
    var request=Map.of("contract_id",contract,"billing_period",month.toString(),"due_date",month.plusDays(9).toString());
    success(HttpMethod.POST,"/api/invoices/from-meter-reading",request,f.tenant(),403);
    success(HttpMethod.POST,"/api/invoices/from-meter-reading",request,login(DevelopmentAccount.LANDLORD_ONE),404);
    success(HttpMethod.POST,"/api/invoices/from-meter-reading",request,f.owner(),422);
    success(HttpMethod.PUT,"/api/properties/"+property+"/tariffs",Map.of("electricity_rate",3500,"water_rate",10000,"internet_fee",50000,"garbage_fee",10000,"other_fees",0),f.owner(),200);
    success(HttpMethod.POST,"/api/meter-readings",Map.of("room_id",f.room(),"contract_id",contract,"billing_period",month.toString(),"recorded_date",java.time.LocalDate.now().toString(),"old_electricity_kwh",100,"new_electricity_kwh",200,"old_water_m3",10,"new_water_m3",20),f.owner(),201);
    success(HttpMethod.PUT,"/api/properties/"+property+"/tariffs",Map.of("electricity_rate",9999,"water_rate",99999,"internet_fee",99999,"garbage_fee",99999,"other_fees",99999),f.owner(),200);
    var invoice=success(HttpMethod.POST,"/api/invoices/from-meter-reading",request,f.owner(),201);
    assertThat(invoice.path("issue_state").asText()).isEqualTo("DRAFT");
    assertThat(invoice.path("total").asLong()).isEqualTo(3010000);
    for(var item:invoice.path("items")) if(item.path("category").asText().equals("ELECTRICITY")) {
      assertThat(item.path("amount").asLong()).isEqualTo(350000);
      assertThat(item.path("quantity").asInt()).isEqualTo(100);
      assertThat(item.path("unit_rate").asInt()).isEqualTo(3500);
    }
    success(HttpMethod.POST,"/api/invoices/from-meter-reading",request,f.owner(),409);
    String id=invoice.path("id").asText();
    var draft=success(HttpMethod.GET,"/api/invoices?state=DRAFT&period="+month,null,f.owner(),200);
    assertThat(draft.path("items").toString()).contains(id);
    success(HttpMethod.GET,"/api/invoices?state=INVALID",null,f.owner(),400);
    success(HttpMethod.GET,"/api/invoices?category=INVALID",null,f.owner(),400);
    success(HttpMethod.POST,"/api/invoices/"+id+"/issue",Map.of("revision",0),f.owner(),200);
    assertThat(success(HttpMethod.GET,"/api/invoices?state=OUTSTANDING&category=ELECTRICITY",null,f.owner(),200).path("items").toString()).contains(id);
    assertThat(success(HttpMethod.GET,"/api/invoices?state=PAID",null,f.owner(),200).path("items").toString()).doesNotContain(id);
    assertThat(success(HttpMethod.GET,"/api/invoices?state=OUTSTANDING&category=ELECTRICITY",null,login(DevelopmentAccount.LANDLORD_ONE),200).path("items").toString()).doesNotContain(id);
  }

  @Autowired com.smartrent.notification.application.ReminderScheduler reminderScheduler;
  @Autowired com.smartrent.media.application.MediaStorageService mediaStorage;

  @Test
  void manualMaintenanceHistoryAndMediaEnforceRelationships() throws Exception {
    var f=fixture();var month=java.time.LocalDate.now().withDayOfMonth(1);
    success(HttpMethod.POST,"/api/contracts",Map.of("room_id",f.room(),"tenant_profile_id",f.profile(),"start_date",month.toString(),"end_date",month.plusMonths(2).toString()),f.owner(),201);
    var body=Map.of("room_id",f.room(),"original_description","Synthetic noise complaint","category","NOISE","priority","HIGH","submission_key",UUID.randomUUID().toString());
    String id=success(HttpMethod.POST,"/api/maintenance-requests",body,f.tenant(),201).path("id").asText();
    assertThat(success(HttpMethod.POST,"/api/maintenance-requests",body,f.tenant(),200).path("id").asText()).isEqualTo(id);
    var changed=new HashMap<String,Object>(body);changed.put("priority","LOW");success(HttpMethod.POST,"/api/maintenance-requests",changed,f.tenant(),409);
    var history=success(HttpMethod.GET,"/api/maintenance-requests/"+id+"/history",null,f.owner(),200);assertThat(history.size()).isEqualTo(1);
    success(HttpMethod.GET,"/api/maintenance-requests/"+id+"/history",null,login(DevelopmentAccount.LANDLORD_ONE),404);
    var uid=UUID.fromString(success(HttpMethod.GET,"/api/users/me",null,f.tenant(),200).path("id").asText());
    var file=mediaStorage.store(new com.smartrent.identity.application.Actor(uid,com.smartrent.identity.domain.AccountRole.TENANT),"MAINTENANCE",UUID.fromString(id),"synthetic.png","image/png",new byte[]{1,2,3});
    assertThat(call(HttpMethod.GET,"/api/media/"+file.id,null,f.owner()).getStatusCode().value()).isEqualTo(200);
    assertThat(call(HttpMethod.GET,"/api/media/"+file.id,null,login(DevelopmentAccount.LANDLORD_ONE)).getStatusCode().value()).isEqualTo(404);
    assertThat(call(HttpMethod.DELETE,"/api/media/"+file.id,null,login(DevelopmentAccount.LANDLORD_ONE)).getStatusCode().value()).isEqualTo(404);
    success(HttpMethod.GET,"/api/media?target_type=MAINTENANCE&target_id="+id,null,login(DevelopmentAccount.TENANT_ONE),404);
    success(HttpMethod.PATCH,"/api/maintenance-requests/"+id+"/status",Map.of("status","CANCELLED","cancellation_reason","Synthetic reason"),f.owner(),200);
    assertThat(success(HttpMethod.GET,"/api/maintenance-requests/"+id+"/history",null,f.tenant(),200).size()).isEqualTo(2);
  }

  @Test
  void residentsCapacityMaintenanceAndAgreementFieldsAreScoped() throws Exception {
    var f=fixture();var today=java.time.LocalDate.now();var start=today.withDayOfMonth(1);
    success(HttpMethod.PATCH,"/api/rooms/"+f.room()+"/details",Map.of("max_occupants",2),f.owner(),200);
    var c=success(HttpMethod.POST,"/api/contracts",Map.of("room_id",f.room(),"tenant_profile_id",f.profile(),"start_date",start.toString(),"end_date",start.plusMonths(2).toString(),"payment_day",5,"terms","Synthetic agreed terms"),f.owner(),201);
    assertThat(c.path("payment_day").asInt()).isEqualTo(5);assertThat(c.path("terms").asText()).isEqualTo("Synthetic agreed terms");
    String route="/api/contracts/"+c.path("id").asText()+"/residents";
    var member=Map.of("full_name","Synthetic roommate","move_in",today.toString());
    success(HttpMethod.POST,route,member,f.tenant(),403);
    var added=success(HttpMethod.POST,route,member,f.owner(),201);
    success(HttpMethod.POST,route,member,f.owner(),422);
    success(HttpMethod.PATCH,"/api/rooms/"+f.room()+"/details",Map.of("max_occupants",1),f.owner(),422);
    assertThat(success(HttpMethod.GET,route,null,f.tenant(),200).size()).isEqualTo(1);
    success(HttpMethod.GET,route,null,login(DevelopmentAccount.LANDLORD_ONE),404);
    success(HttpMethod.PATCH,route+"/"+added.path("id").asText(),Map.of("move_out",today.toString()),f.owner(),204);
    assertThat(success(HttpMethod.GET,route,null,f.tenant(),200).get(0).path("move_out").asText()).isEqualTo(today.toString());
    var empty=fixture();success(HttpMethod.PATCH,"/api/rooms/"+empty.room(),Map.of("status","MAINTENANCE"),empty.owner(),200);
    assertThat(success(HttpMethod.GET,"/api/rooms/"+empty.room(),null,empty.owner(),200).path("status").asText()).isEqualTo("MAINTENANCE");
    success(HttpMethod.POST,"/api/contracts",Map.of("room_id",empty.room(),"tenant_profile_id",empty.profile(),"start_date",start.toString(),"end_date",start.plusMonths(2).toString()),empty.owner(),422);
  }

  @Test
  void paymentRemindersAreSevenDaysDueAndOverdueWithoutDuplicates() throws Exception {
    var f=fixture();var month=java.time.LocalDate.now().withDayOfMonth(1);var due=month.plusDays(20);
    String c=success(HttpMethod.POST,"/api/contracts",Map.of("room_id",f.room(),"tenant_profile_id",f.profile(),"start_date",month.toString(),"end_date",month.plusMonths(2).toString()),f.owner(),201).path("id").asText();
    var invoice=success(HttpMethod.POST,"/api/invoices",Map.of("contract_id",c,"billing_period",month.toString(),"due_date",due.toString(),"items",List.of(Map.of("category","RENT","description","Synthetic rent","amount",1000))),f.owner(),201);
    String id=invoice.path("id").asText();success(HttpMethod.POST,"/api/invoices/"+id+"/issue",Map.of("revision",0),f.owner(),200);
    reminderScheduler.checkAt(due.minusDays(8));assertThat(reminderCount(id)).isZero();
    reminderScheduler.checkAt(due.minusDays(7));reminderScheduler.checkAt(due.minusDays(7));assertThat(reminderCount(id)).isEqualTo(2);
    reminderScheduler.checkAt(due);reminderScheduler.checkAt(due);assertThat(reminderCount(id)).isEqualTo(4);
    reminderScheduler.checkAt(due.plusDays(1));reminderScheduler.checkAt(due.plusDays(2));assertThat(reminderCount(id)).isEqualTo(6);
  }

  private long reminderCount(String invoice) throws Exception {
    try(var connection=java.sql.DriverManager.getConnection(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword());var statement=connection.prepareStatement("SELECT count(*) FROM notifications WHERE invoice_id=CAST(? AS uuid) AND type='PAYMENT_REMINDER'")){statement.setString(1,invoice);try(var rows=statement.executeQuery()){rows.next();return rows.getLong(1);}}
  }

  @Test
  void invoiceReceivingQrIsOwnerSuppliedScopedAndDoesNotConfirmMoney() throws Exception {
    var f = fixture();
    var other = login(DevelopmentAccount.LANDLORD_ONE);
    var stranger = login(DevelopmentAccount.TENANT_ONE);
    var period = java.time.LocalDate.now().withDayOfMonth(1);
    var contract = success(HttpMethod.POST, "/api/contracts", Map.of(
        "room_id", f.room(), "tenant_profile_id", f.profile(),
        "start_date", period.toString(), "end_date", period.plusMonths(1).minusDays(1).toString()), f.owner(), 201);
    var invoice = success(HttpMethod.POST, "/api/invoices", Map.of(
        "contract_id", contract.path("id").asText(), "billing_period", period.toString(),
        "due_date", period.plusMonths(1).minusDays(1).toString(),
        "items", List.of(Map.of("category", "RENT", "description", "Tiền phòng", "amount", 1000))), f.owner(), 201);
    String id = invoice.path("id").asText(), route = "/api/invoices/" + id + "/payment-qr";
    success(HttpMethod.GET, route, null, f.tenant(), 404);
    success(HttpMethod.POST, "/api/invoices/" + id + "/issue", Map.of("revision", 0), f.owner(), 200);
    assertThat(success(HttpMethod.GET, route, null, f.tenant(), 200).path("qr").isNull()).isTrue();
    success(HttpMethod.GET, route, null, other, 404);
    success(HttpMethod.GET, route, null, stranger, 404);
    assertThat(http.getForEntity(route, String.class).getStatusCode().value()).isEqualTo(401);

    var bytes = new java.io.ByteArrayOutputStream();
    javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(160, 160,
        java.awt.image.BufferedImage.TYPE_INT_RGB), "png", bytes);
    var form = new org.springframework.util.LinkedMultiValueMap<String, Object>();
    var fileHeaders = new HttpHeaders(); fileHeaders.setContentType(MediaType.IMAGE_PNG);
    var file = new org.springframework.core.io.ByteArrayResource(bytes.toByteArray()) {
      @Override public String getFilename() { return "payment-qr.png"; }
    };
    form.add("file", new HttpEntity<>(file, fileHeaders));
    var headers = new HttpHeaders(); headers.setBearerAuth(f.owner());
    headers.setContentType(MediaType.MULTIPART_FORM_DATA);
    var denied = new HttpHeaders(); denied.addAll(headers); denied.setBearerAuth(f.tenant());
    assertThat(http.exchange(route, HttpMethod.POST, new HttpEntity<>(form, denied), String.class)
        .getStatusCode().value()).isEqualTo(403);
    denied.setBearerAuth(other);
    assertThat(http.exchange(route, HttpMethod.POST, new HttpEntity<>(form, denied), String.class)
        .getStatusCode().value()).isEqualTo(404);
    var uploaded = http.exchange(route, HttpMethod.POST, new HttpEntity<>(form, headers), String.class);
    assertThat(uploaded.getStatusCode().value()).isEqualTo(200);
    String media = json.readTree(uploaded.getBody()).path("qr").path("id").asText();
    assertThat(media).isNotBlank();
    // A valid tenant attachment with the reserved filename still cannot replace the owner's QR.
    form.add("target_type", "INVOICE"); form.add("target_id", id);
    denied.setBearerAuth(f.tenant());
    assertThat(http.exchange("/api/media/upload", HttpMethod.POST, new HttpEntity<>(form, denied), String.class)
        .getStatusCode().value()).isEqualTo(201);
    assertThat(success(HttpMethod.GET, route, null, f.tenant(), 200).path("qr").path("id").asText()).isEqualTo(media);
    success(HttpMethod.GET, "/api/media/" + media, null, stranger, 404);
    var actual = success(HttpMethod.GET, "/api/invoices/" + id, null, f.tenant(), 200);
    assertThat(actual.path("paid").asLong()).isZero();
    assertThat(actual.path("outstanding").asLong()).isEqualTo(1000);
    assertThat(actual.path("receipts").size()).isZero();
    assertThat(success(HttpMethod.GET, route, null, f.tenant(), 200).path("status").asText()).isEqualTo("MANUAL");

    // Synthetic NAPAS account QR. The generated payload must follow actual ledger changes.
    String payload = "00020101021138540010A00000072701240006970422011012345678900208QRIBFTTA5303704540410005802VN62110807OLDNOTE6304A21A";
    bytes.reset();
    com.google.zxing.client.j2se.MatrixToImageWriter.writeToStream(
        new com.google.zxing.MultiFormatWriter().encode(payload, com.google.zxing.BarcodeFormat.QR_CODE, 480, 480), "PNG", bytes);
    var dynamicForm = new org.springframework.util.LinkedMultiValueMap<String, Object>();
    dynamicForm.add("file", new HttpEntity<>(new org.springframework.core.io.ByteArrayResource(bytes.toByteArray()) {
      @Override public String getFilename() { return "payment-qr.png"; }
    }, fileHeaders));
    assertThat(http.exchange(route, HttpMethod.POST, new HttpEntity<>(dynamicForm, headers), String.class)
        .getStatusCode().value()).isEqualTo(200);
    var ready = success(HttpMethod.GET, route, null, f.tenant(), 200);
    assertThat(ready.path("status").asText()).isEqualTo("READY");
    assertThat(ready.path("transfer_qr").path("amount").asLong()).isEqualTo(1000);
    assertThat(ready.path("transfer_qr").path("reference").asText()).isEqualTo("SR" + id.replace("-", "").toUpperCase(java.util.Locale.ROOT));
    var receipt = success(HttpMethod.POST, "/api/invoices/" + id + "/receipts", Map.of(
        "submission_key", UUID.randomUUID().toString(), "amount", 400,
        "received_date", period.toString(), "method", "CASH", "reference", "synthetic-qr-receipt",
        "allocations", List.of(Map.of("item_id", actual.path("items").get(0).path("id").asText(), "amount", 400))), f.owner(), 200);
    ready = success(HttpMethod.GET, route, null, f.tenant(), 200);
    assertThat(ready.path("transfer_qr").path("amount").asLong()).isEqualTo(600);
    assertThat(ready.path("transfer_qr").path("invoice_revision").asLong()).isEqualTo(receipt.path("revision").asLong());
    var image = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(java.util.Base64.getDecoder().decode(
        ready.path("transfer_qr").path("image_data_url").asText().split(",")[1])));
    String decoded = new com.google.zxing.MultiFormatReader().decode(new com.google.zxing.BinaryBitmap(
        new com.google.zxing.common.HybridBinarizer(new com.google.zxing.client.j2se.BufferedImageLuminanceSource(image))),
        Map.of(com.google.zxing.DecodeHintType.POSSIBLE_FORMATS, List.of(com.google.zxing.BarcodeFormat.QR_CODE),
            com.google.zxing.DecodeHintType.TRY_HARDER, true)).getText();
    assertThat(decoded).contains("5403600").contains("SR" + id.replace("-", "").toUpperCase(java.util.Locale.ROOT));
    var unchanged = success(HttpMethod.GET, "/api/invoices/" + id, null, f.tenant(), 200);
    assertThat(unchanged.path("paid").asLong()).isEqualTo(400);
    assertThat(unchanged.path("receipts").size()).isEqualTo(1);
    success(HttpMethod.GET, route, null, other, 404);
    success(HttpMethod.GET, route, null, stranger, 404);
  }

  @Test
  void internalPartialLedgerIsScopedAndPreservesActualDebt() throws Exception {
    var f=fixture();var other=login(DevelopmentAccount.LANDLORD_ONE);
    var unrelated=login(DevelopmentAccount.TENANT_ONE);
    success(HttpMethod.PATCH,"/api/rooms/"+f.room()+"/details",Map.of("monthly_rent",2500000),f.owner(),200);
    var today=java.time.LocalDate.now();var period=today.withDayOfMonth(1);
    String contract=success(HttpMethod.POST,"/api/contracts",Map.of("room_id",f.room(),"tenant_profile_id",f.profile(),"start_date",period.toString(),"end_date",period.plusMonths(2).minusDays(1).toString()),f.owner(),201).path("id").asText();
    assertThat(http.getForEntity("/api/public/rooms/"+f.room(),String.class).getStatusCode().value()).isEqualTo(401);
    var input=Map.of("contract_id",contract,"billing_period",period.toString(),"due_date",today.toString(),"items",List.of(Map.of("category","RENT","description","Rent","amount",2500000),Map.of("category","ELECTRICITY","description","Electricity","amount",350000),Map.of("category","WATER","description","Water","amount",100000)));
    var invoice=success(HttpMethod.POST,"/api/invoices",input,f.owner(),201);String id=invoice.path("id").asText();
    success(HttpMethod.POST,"/api/invoices",input,f.owner(),409);
    success(HttpMethod.POST,"/api/payments",Map.of("contract_id",contract,"billing_period",period.toString(),"due_date",today.toString(),"amount",2950000),f.owner(),409);
    success(HttpMethod.GET,"/api/invoices/"+id,null,other,404);success(HttpMethod.GET,"/api/invoices/"+id,null,unrelated,404);
    success(HttpMethod.POST,"/api/invoices/"+id+"/issue",Map.of("revision",0),f.tenant(),403);
    invoice=success(HttpMethod.POST,"/api/invoices/"+id+"/issue",Map.of("revision",0),f.owner(),200);
    var proof=Map.of("submission_key",UUID.randomUUID().toString(),"note","Synthetic transfer reference");
    var pending=success(HttpMethod.POST,"/api/invoices/"+id+"/proofs",proof,f.tenant(),200);assertThat(pending.path("paid").asLong()).isZero();
    String rent="",water="";for(var item:invoice.path("items")){if(item.path("category").asText().equals("RENT"))rent=item.path("id").asText();if(item.path("category").asText().equals("WATER"))water=item.path("id").asText();}
    var receipt=Map.of("submission_key",UUID.randomUUID().toString(),"amount",2600000,"received_date",today.toString(),"method","CASH","reference",UUID.randomUUID().toString(),"allocations",List.of(Map.of("item_id",rent,"amount",2500000),Map.of("item_id",water,"amount",100000)));
    success(HttpMethod.POST,"/api/invoices/"+id+"/receipts",receipt,f.tenant(),403);
    invoice=success(HttpMethod.POST,"/api/invoices/"+id+"/receipts",receipt,f.owner(),200);
    assertThat(invoice.path("paid").asLong()).isEqualTo(2600000);assertThat(invoice.path("outstanding").asLong()).isEqualTo(350000);assertThat(invoice.path("payment_state").asText()).isEqualTo("PARTIAL");
    var changed=new HashMap<String,Object>(receipt);changed.put("amount",2600001);
    success(HttpMethod.POST,"/api/invoices/"+id+"/receipts",changed,f.owner(),409);
    var overpaid=new HashMap<String,Object>(receipt);overpaid.put("submission_key",UUID.randomUUID().toString());overpaid.put("reference",UUID.randomUUID().toString());
    success(HttpMethod.POST,"/api/invoices/"+id+"/receipts",overpaid,f.owner(),400);
    assertThat(success(HttpMethod.GET,"/api/invoices/report?month="+period,null,f.owner(),200).path("received").asLong()).isGreaterThanOrEqualTo(2600000);
    success(HttpMethod.GET,"/api/invoices/report?month="+period,null,f.tenant(),403);
    var repeats=parallel(()->call(HttpMethod.POST,"/api/invoices/"+id+"/receipts",receipt,f.owner()));for(var repeat:repeats)assertThat(repeat.getStatusCode().value()).isEqualTo(200);
    invoice=success(HttpMethod.GET,"/api/invoices/"+id,null,f.tenant(),200);assertThat(invoice.path("receipts").size()).isEqualTo(1);
    success(HttpMethod.POST,"/api/invoices/"+id+"/receipts/"+invoice.path("receipts").get(0).path("id").asText()+"/reverse",Map.of("revision",invoice.path("revision").asLong(),"reason","Synthetic correction"),f.owner(),200);
    invoice=success(HttpMethod.GET,"/api/invoices/"+id,null,f.tenant(),200);assertThat(invoice.path("paid").asLong()).isZero();assertThat(invoice.path("outstanding").asLong()).isEqualTo(2950000);
  }

  @Test
  void newContractNeedsBothConfirmationsFullDepositAndBothHandoverAcknowledgements() throws Exception {
    var f=fixture();var today=java.time.LocalDate.now();
    var response=call(HttpMethod.POST,"/api/contracts",Map.of("room_id",f.room(),"tenant_profile_id",f.profile(),"start_date",today.toString(),"end_date",today.plusMonths(2).toString(),"monthly_rent",2500000,"deposit_amount",2500000),f.owner());
    assertThat(response.getStatusCode().value()).isEqualTo(201);var draft=json.readTree(response.getBody());assertThat(draft.path("status").asText()).isEqualTo("DRAFT");String id=draft.path("id").asText();
    success(HttpMethod.POST,"/api/contracts/"+id+"/lifecycle",Map.of("action","ACTIVATE"),f.owner(),422);
    success(HttpMethod.GET,"/api/rooms/"+f.room(),null,f.tenant(),404);
    success(HttpMethod.POST,"/api/contracts/"+id+"/sign",Map.of("signature","Synthetic signature"),f.tenant(),422);
    success(HttpMethod.POST,"/api/contracts/"+id+"/lifecycle",Map.of("action","REQUEST_CONFIRMATION"),f.owner(),200);
    success(HttpMethod.POST,"/api/contracts/"+id+"/sign",Map.of("signature","Synthetic owner signature"),f.owner(),200);
    var confirmed=success(HttpMethod.POST,"/api/contracts/"+id+"/sign",Map.of("signature","Synthetic tenant signature"),f.tenant(),200);assertThat(confirmed.path("status").asText()).isEqualTo("CONFIRMED");
    success(HttpMethod.POST,"/api/contracts/"+id+"/lifecycle",Map.of("action","CONFIRM_HANDOVER"),f.owner(),422);
    success(HttpMethod.POST,"/api/contracts/"+id+"/lifecycle",Map.of("action","ACTIVATE"),login(DevelopmentAccount.LANDLORD_ONE),404);
    success(HttpMethod.POST,"/api/contracts/"+id+"/deposit",Map.of("amount",2500000),f.owner(),201);
    success(HttpMethod.POST,"/api/contracts/"+id+"/lifecycle",Map.of("action","CONFIRM_HANDOVER"),f.owner(),200);
    success(HttpMethod.POST,"/api/contracts/"+id+"/lifecycle",Map.of("action","ACTIVATE"),f.owner(),422);
    success(HttpMethod.POST,"/api/contracts/"+id+"/lifecycle",Map.of("action","CONFIRM_HANDOVER"),f.tenant(),200);
    var active=success(HttpMethod.POST,"/api/contracts/"+id+"/lifecycle",Map.of("action","ACTIVATE"),f.owner(),200);assertThat(active.path("status").asText()).isEqualTo("ACTIVE");assertThat(active.path("activation_at").isNull()).isFalse();
    success(HttpMethod.GET,"/api/rooms/"+f.room(),null,f.tenant(),200);
  }

  @Test
  void handoverRespectsStartDateAndZeroDepositWithoutInventingReceipt() throws Exception {
    var today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
    for (int offset : List.of(-3,0,2)) {
      var f=fixture();var start=today.plusDays(offset);
      var end=offset<0?today.minusDays(1):start.plusMonths(2);
      var created=call(HttpMethod.POST,"/api/contracts",Map.of("room_id",f.room(),"tenant_profile_id",f.profile(),"start_date",start.toString(),"end_date",end.toString(),"monthly_rent",2500000,"deposit_amount",0),f.owner());
      assertThat(created.getStatusCode().value()).isEqualTo(201);
      var id=json.readTree(created.getBody()).path("id").asText();
      var blocked=success(HttpMethod.POST,"/api/contracts/"+id+"/lifecycle",Map.of("action","CONFIRM_HANDOVER"),f.tenant(),422);
      assertThat(blocked.path("error").path("code").asText()).isEqualTo("HANDOVER_SIGNATURES_REQUIRED");
      success(HttpMethod.POST,"/api/contracts/"+id+"/lifecycle",Map.of("action","REQUEST_CONFIRMATION"),f.owner(),200);
      success(HttpMethod.POST,"/api/contracts/"+id+"/sign",Map.of("signature","Synthetic owner signature"),f.owner(),200);
      success(HttpMethod.POST,"/api/contracts/"+id+"/sign",Map.of("signature","Synthetic tenant signature"),f.tenant(),200);
      var result=success(HttpMethod.POST,"/api/contracts/"+id+"/lifecycle",Map.of("action","CONFIRM_HANDOVER"),f.tenant(),offset==0?200:422);
      if(offset!=0) {
        assertThat(result.path("error").path("code").asText()).isEqualTo(offset>0?"HANDOVER_NOT_STARTED":"HANDOVER_CONTRACT_ENDED");
        assertThat(success(HttpMethod.GET,"/api/contracts/"+id,null,f.tenant(),200).path("tenant_handover_at").isNull()).isTrue();
      } else {
        assertThat(result.path("tenant_handover_at").isNull()).isFalse();
        var persisted=success(HttpMethod.GET,"/api/contracts/"+id,null,f.tenant(),200);
        var repeated=success(HttpMethod.POST,"/api/contracts/"+id+"/lifecycle",Map.of("action","CONFIRM_HANDOVER"),f.tenant(),200);
        assertThat(repeated.path("tenant_handover_at")).isEqualTo(persisted.path("tenant_handover_at"));
      }
      success(HttpMethod.GET,"/api/contracts/"+id+"/deposit",null,f.tenant(),404);
    }
  }

  @Test
  void depositInstructionsAndTenantReportKeepReceiptOwnerControlled() throws Exception {
    var f = fixture();
    var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
    var created = call(HttpMethod.POST, "/api/contracts", Map.of("room_id",f.room(),
        "tenant_profile_id",f.profile(),"start_date",today.toString(),"end_date",today.plusMonths(2).toString(),
        "monthly_rent",3500000,"deposit_amount",3200000), f.owner());
    assertThat(created.getStatusCode().value()).isEqualTo(201);
    String id = json.readTree(created.getBody()).path("id").asText();
    String path = "/api/contracts/" + id + "/deposit";
    assertThat(success(HttpMethod.GET,path+"/payment-instructions",null,f.tenant(),200).path("status").asText()).isEqualTo("NOT_PAYABLE");
    success(HttpMethod.POST,"/api/contracts/"+id+"/lifecycle",Map.of("action","REQUEST_CONFIRMATION"),f.owner(),200);
    success(HttpMethod.PUT,"/api/landlords/bank-account",Map.of("bank_bin","970422","bank_name","Synthetic Bank",
        "account_number","0123456789","account_holder_name","SYNTHETIC OWNER"),f.owner(),200);
    var response = call(HttpMethod.GET,path+"/payment-instructions",null,f.tenant());
    assertThat(response.getHeaders().getCacheControl()).contains("no-store");
    var instructions = json.readTree(response.getBody());
    assertThat(instructions.path("amount").asLong()).isEqualTo(3200000);
    assertThat(instructions.path("status").asText()).isEqualTo("AWAITING_PAYMENT");
    assertThat(instructions.path("bank_account").path("account_number").asText()).isEqualTo("0123456789");
    String reference = "SD"+id.replace("-", "").toUpperCase(java.util.Locale.ROOT);
    assertThat(instructions.path("reference").asText()).isEqualTo(reference);
    byte[] image = Base64.getDecoder().decode(instructions.path("qr_image_data_url").asText().split(",",2)[1]);
    var bitmap = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(image));
    String payload = new com.google.zxing.MultiFormatReader().decode(new com.google.zxing.BinaryBitmap(
        new com.google.zxing.common.HybridBinarizer(new com.google.zxing.client.j2se.BufferedImageLuminanceSource(bitmap)))).getText();
    assertThat(payload).contains("970422","0123456789","54073200000",reference,"QRIBFTTA");
    success(HttpMethod.GET,path+"/payment-instructions",null,null,401);
    for (var account : List.of(DevelopmentAccount.LANDLORD_ONE, DevelopmentAccount.TENANT_ONE)) {
      var other = login(account);
      success(HttpMethod.GET,path+"/payment-instructions",null,other,404);
      success(HttpMethod.POST,path+"/payment-report",Map.of("submission_key",UUID.randomUUID(),"revision",0),other,account == DevelopmentAccount.LANDLORD_ONE ? 403 : 404);
    }
    var report = Map.of("submission_key",UUID.randomUUID(),"note","Synthetic bank reference","revision",0);
    success(HttpMethod.POST,path+"/payment-report",report,null,401);
    success(HttpMethod.POST,path+"/payment-report",report,f.owner(),403);
    var attempts = parallel(() -> call(HttpMethod.POST,path+"/payment-report",report,f.tenant()));
    for (var attempt : attempts) assertThat(attempt.getStatusCode().value()).isEqualTo(200);
    var thread = success(HttpMethod.GET,"/api/cases/contract/"+id,null,f.owner(),200);
    assertThat(thread.path("messages").size()).isEqualTo(1);
    assertThat(thread.path("messages").get(0).path("body").asText()).contains("3200000",reference,"chưa xác nhận");
    success(HttpMethod.GET,path,null,f.tenant(),404);
    success(HttpMethod.POST,path,Map.of("amount",3200000),f.tenant(),403);
    assertThat(success(HttpMethod.GET,"/api/notifications?page_size=100",null,f.owner(),200).path("items").toString()).contains(id);
    var stale = Map.of("submission_key",UUID.randomUUID(),"note","Retry with stale revision","revision",0);
    success(HttpMethod.POST,path+"/payment-report",stale,f.tenant(),409);
    success(HttpMethod.POST,path,Map.of("amount",3200000),f.owner(),201);
    var received = success(HttpMethod.GET,path+"/payment-instructions",null,f.tenant(),200);
    assertThat(received.path("status").asText()).isEqualTo("RECORDED");
    assertThat(received.path("qr_image_data_url").isNull()).isTrue();
    assertThat(received.path("receipt").path("amount").asLong()).isEqualTo(3200000);
    success(HttpMethod.POST,path+"/payment-report",stale,f.tenant(),422);
    var unchanged = success(HttpMethod.GET,"/api/contracts/"+id,null,f.tenant(),200);
    assertThat(unchanged.path("status").asText()).isEqualTo("PENDING_CONFIRMATION");
    assertThat(unchanged.path("tenant_handover_at").isNull()).isTrue();
  }

  @Test
  void endingContractRequiresDebtAndDepositSettlement() throws Exception {
    var f = fixture();
    var today = java.time.LocalDate.now();
    var period = today.withDayOfMonth(1);
    String contract = success(HttpMethod.POST, "/api/contracts", Map.of(
        "room_id", f.room(), "tenant_profile_id", f.profile(),
        "start_date", period.toString(), "end_date", period.plusMonths(2).minusDays(1).toString(),
        "monthly_rent", 1000, "deposit_amount", 500), f.owner(), 201).path("id").asText();
    markLegacyActive(contract);
    var invoice = success(HttpMethod.POST, "/api/invoices", Map.of(
        "contract_id", contract, "billing_period", period.toString(), "due_date", today.toString(),
        "items", List.of(Map.of("category", "RENT", "description", "Synthetic rent", "amount", 1000))), f.owner(), 201);
    String id = invoice.path("id").asText();
    invoice = success(HttpMethod.POST, "/api/invoices/" + id + "/issue", Map.of("revision", 0), f.owner(), 200);
    String end = "/api/contracts/" + contract;
    success(HttpMethod.PATCH, end, Map.of("status", "TERMINATED"), f.tenant(), 403);
    success(HttpMethod.PATCH, end, Map.of("status", "TERMINATED"), login(DevelopmentAccount.LANDLORD_ONE), 404);
    success(HttpMethod.PATCH, end, Map.of("status", "TERMINATED"), f.owner(), 422);
    assertThat(success(HttpMethod.GET, end, null, f.owner(), 200).path("status").asText()).isEqualTo("ACTIVE");
    success(HttpMethod.POST, "/api/invoices/" + id + "/receipts", Map.of(
        "submission_key", UUID.randomUUID().toString(), "amount", 1000,
        "received_date", today.toString(), "method", "CASH", "reference", "Synthetic settlement",
        "allocations", List.of(Map.of("item_id", invoice.path("items").get(0).path("id").asText(), "amount", 1000))), f.owner(), 200);
    success(HttpMethod.PATCH, end, Map.of("status", "TERMINATED"), f.owner(), 422);
    String deposit = success(HttpMethod.POST, end + "/deposit", Map.of("amount", 500), f.owner(), 201).path("id").asText();
    success(HttpMethod.PATCH, end, Map.of("status", "TERMINATED"), f.owner(), 422);
    success(HttpMethod.POST, "/api/deposits/" + deposit + "/resolve", Map.of(
        "refund_amount", 500, "deduction_amount", 0, "deduction_reason", "Synthetic full refund"), f.owner(), 422);
    command(f.owner(),contract,"/checkout",Map.of("revision",0,"checkout_date",today.toString(),"refund_amount",500,"deduction_amount",0,"note","Bàn giao đầy đủ"),200);
    command(f.tenant(),contract,"/checkout/respond",Map.of("revision",0,"accept",false,"response","Cần kiểm tra lại"),200);
    command(f.owner(),contract,"/checkout/complete",Map.of("revision",0,"money_reference","Synthetic refund"),422);
    command(f.owner(),contract,"/checkout",Map.of("revision",0,"checkout_date",today.toString(),"refund_amount",500,"deduction_amount",0,"note","Đã kiểm tra lại"),200);
    command(f.tenant(),contract,"/checkout/respond",Map.of("revision",1,"accept",true,"response","Đồng ý"),200);
    zeroReading(f.owner(),f.room(),contract,today);
    long expected=com.smartrent.payment.application.RentProration.quote(1000,period,period,today).amount();
    invoice=success(HttpMethod.GET,"/api/invoices/"+id,null,f.owner(),200);
    if(expected<1000){
      invoice=success(HttpMethod.POST,"/api/invoices/"+id+"/adjustments",Map.of("item_id",invoice.path("items").get(0).path("id").asText(),"submission_key",UUID.randomUUID(),"delta",expected-1000,"reason","Chốt tiền phòng theo ngày trả","revision",invoice.path("revision").asLong()),f.owner(),200);
      command(f.owner(),contract,"/checkout/complete",Map.of("revision",1,"money_reference","Synthetic refund"),422);
      success(HttpMethod.POST,"/api/invoices/"+id+"/refunds",Map.of("item_id",invoice.path("items").get(0).path("id").asText(),"submission_key",UUID.randomUUID(),"amount",1000-expected,"refunded_date",today.toString(),"reference","Hoàn tiền phòng dư thực tế","revision",invoice.path("revision").asLong()),f.owner(),200);
    }
    command(f.tenant(),contract,"/checkout/complete",Map.of("revision",1,"money_reference","Fake"),403);
    command(f.owner(),contract,"/checkout/complete",Map.of("revision",1,"money_reference","Synthetic refund"),200);
    assertThat(success(HttpMethod.GET,end,null,f.owner(),200).path("status").asText()).isEqualTo("TERMINATED");
  }

  @Test
  void disputedCheckoutWithdrawalIsScopedRetrySafeAndAllowsRenewal() throws Exception {
    var f = fixture();
    var today = java.time.LocalDate.now();
    String id = success(HttpMethod.POST, "/api/contracts", Map.of(
        "room_id", f.room(), "tenant_profile_id", f.profile(),
        "start_date", today.minusMonths(1).toString(), "end_date", today.minusDays(1).toString(),
        "monthly_rent", 1000, "deposit_amount", 500), f.owner(), 201).path("id").asText();
    success(HttpMethod.POST, "/api/contracts/"+id+"/deposit", Map.of("amount",500), f.owner(),201);
    var beforeDeposit = success(HttpMethod.GET,"/api/contracts/"+id+"/deposit",null,f.owner(),200);
    command(f.owner(),id,"/checkout",Map.of("revision",0,"checkout_date",today.minusDays(1).toString(),
        "refund_amount",400,"deduction_amount",100,"note","Original inspection"),200);
    command(f.tenant(),id,"/checkout/respond",Map.of("revision",0,"accept",false,"response","Disputed deduction"),200);
    command(f.owner(),id,"/renewal",Map.of("end_date",today.plusYears(1).toString(),"monthly_rent",1000,"deposit_amount",500),422);
    String path="/api/contracts/"+id+"/operations/checkout/withdraw";
    var body=Map.of("revision",0,"submission_key",UUID.randomUUID());
    success(HttpMethod.POST,path,body,null,401);
    success(HttpMethod.POST,path,body,f.tenant(),403);
    success(HttpMethod.POST,path,body,login(DevelopmentAccount.LANDLORD_ONE),404);
    command(f.owner(),id,"/checkout/withdraw",Map.of("revision",99),409);
    var responses=parallel(()->call(HttpMethod.POST,path,body,f.owner()));
    assertThat(responses).allMatch(r->r.getStatusCode().value()==200);
    var view=success(HttpMethod.GET,"/api/contracts/"+id+"/operations",null,f.tenant(),200);
    var checkout=view.path("checkout");
    assertThat(checkout.path("state").asText()).isEqualTo("SUPERSEDED");
    assertThat(checkout.path("revision").asLong()).isEqualTo(1);
    assertThat(checkout.path("note").asText()).isEqualTo("Original inspection");
    assertThat(checkout.path("tenant_response").asText()).isEqualTo("Disputed deduction");
    assertThat(checkout.path("refund_amount").asLong()).isEqualTo(400);
    assertThat(view.path("checkout_history").size()).isEqualTo(1);
    assertThat(success(HttpMethod.GET,"/api/contracts/"+id+"/deposit",null,f.owner(),200)).isEqualTo(beforeDeposit);
    success(HttpMethod.POST,path,Map.of("revision",1,"submission_key",body.get("submission_key")),f.owner(),409);
    command(f.tenant(),id,"/checkout/respond",Map.of("revision",0,"accept",true,"response","Late reply"),409);
    command(f.tenant(),id,"/checkout/respond",Map.of("revision",1,"accept",true,"response","Late reply"),422);
    var renewal=command(f.owner(),id,"/renewal",Map.of("end_date",today.plusYears(1).toString(),"monthly_rent",1000,"deposit_amount",500),200).path("renewal");
    var next=success(HttpMethod.GET,"/api/contracts/"+renewal.path("successor_id").asText(),null,f.owner(),200);
    assertThat(next.path("status").asText()).isEqualTo("DRAFT");
    assertThat(next.path("start_date").asText()).isEqualTo(today.toString());
    assertThat(success(HttpMethod.GET,"/api/contracts/"+id+"/deposit",null,f.owner(),200)).isEqualTo(beforeDeposit);
  }

  @Test
  void proposedCheckoutCanBeWithdrawnAndReproposedButAgreedCannot() throws Exception {
    var f=fixture();var today=java.time.LocalDate.now();
    String id=success(HttpMethod.POST,"/api/contracts",Map.of("room_id",f.room(),"tenant_profile_id",f.profile(),
        "start_date",today.toString(),"end_date",today.plusMonths(1).toString()),f.owner(),201).path("id").asText();
    command(f.owner(),id,"/checkout",Map.of("revision",0,"checkout_date",today.toString(),"refund_amount",0,"deduction_amount",0,"note","First proposal"),200);
    command(f.owner(),id,"/checkout/withdraw",Map.of("revision",0),200);
    command(f.owner(),id,"/checkout/withdraw",Map.of("revision",1),422);
    var view=command(f.owner(),id,"/checkout",Map.of("revision",1,"checkout_date",today.toString(),"refund_amount",0,"deduction_amount",0,"note","Replacement"),200);
    assertThat(view.path("checkout").path("revision").asLong()).isEqualTo(2);
    assertThat(view.path("checkout_history").size()).isEqualTo(2);
    assertThat(view.path("checkout_history").get(1).path("note").asText()).isEqualTo("First proposal");
    command(f.tenant(),id,"/checkout/respond",Map.of("revision",2,"accept",true,"response","Agreed"),200);
    command(f.owner(),id,"/checkout/withdraw",Map.of("revision",2),422);
    zeroReading(f.owner(),f.room(),id,today);
    var bill=success(HttpMethod.POST,"/api/invoices",Map.of("contract_id",id,"billing_period",today.withDayOfMonth(1).toString(),"due_date",today.toString(),
        "items",List.of(Map.of("category","OTHER","description","Synthetic final bill","amount",1))),f.owner(),201);
    bill=success(HttpMethod.POST,"/api/invoices/"+bill.path("id").asText()+"/issue",Map.of("revision",0),f.owner(),200);
    success(HttpMethod.POST,"/api/invoices/"+bill.path("id").asText()+"/receipts",Map.of("submission_key",UUID.randomUUID(),"amount",1,
        "received_date",today.toString(),"method","CASH","reference","Synthetic settlement", "allocations",List.of(Map.of("item_id",bill.path("items").get(0).path("id").asText(),"amount",1))),f.owner(),200);
    command(f.owner(),id,"/checkout/complete",Map.of("revision",2,"money_reference","Synthetic no deposit"),200);
    command(f.owner(),id,"/checkout/withdraw",Map.of("revision",2),422);
  }

  private void markLegacyActive(String id) throws Exception {
    try(var c=app();var stmt=c.prepareStatement("UPDATE contracts SET status='ACTIVE',legacy_activation=true WHERE id=?")){
      stmt.setObject(1,UUID.fromString(id));stmt.executeUpdate();
    }
  }

  private java.sql.Connection app() throws Exception {
    return java.sql.DriverManager.getConnection(
        POSTGRES.getJdbcUrl(), "smartrent_app", APP_PASSWORD);
  }

  @Autowired com.smartrent.payment.application.InvoiceService utilityInvoiceService;
  @Autowired com.smartrent.notification.application.UtilityAlertNotifications utilityNotifications;

  @Test
  void utilityInsightsUseIssuedOwnHistoryAndAtomicDeduplicatedWarnings() throws Exception {
    var f=fixture();var first=java.time.LocalDate.now().withDayOfMonth(1).minusMonths(6);
    String property=success(HttpMethod.GET,"/api/rooms/"+f.room(),null,f.owner(),200).path("property_id").asText();
    success(HttpMethod.PUT,"/api/properties/"+property+"/tariffs",Map.of("electricity_rate",3000,"water_rate",10000,"internet_fee",0,"garbage_fee",0,"other_fees",0),f.owner(),200);
    String contract=success(HttpMethod.POST,"/api/contracts",Map.of("room_id",f.room(),"tenant_profile_id",f.profile(),"start_date",first.toString(),"end_date",first.plusYears(1).minusDays(1).toString(),"monthly_rent",1000),f.owner(),201).path("id").asText();
    String route="/api/contracts/"+contract+"/utility-insights";
    assertThat(http.getForEntity(route,String.class).getStatusCode().value()).isEqualTo(401);
    success(HttpMethod.GET,route,null,f.owner(),403);
    success(HttpMethod.GET,route,null,login(DevelopmentAccount.TENANT_ONE),404);
    success(HttpMethod.POST,route+"/ai-preview",Map.of("billing_period",first.toString()),login(DevelopmentAccount.TENANT_ONE),404);
    success(HttpMethod.GET,route+"?months=13",null,f.tenant(),400);
    java.math.BigDecimal electricity=java.math.BigDecimal.ZERO,water=java.math.BigDecimal.ZERO;
    JsonNode latest=null;
    for(int index=0;index<5;index++) {
      var period=first.plusMonths(index);long days=period.lengthOfMonth();
      var nextElectricity=electricity.add(java.math.BigDecimal.valueOf(index==0?0:days*(index==4?15:10)));
      var nextWater=water.add(java.math.BigDecimal.valueOf(index==0?0:days));
      success(HttpMethod.POST,"/api/meter-readings",Map.of("room_id",f.room(),"contract_id",contract,"billing_period",period.toString(),"recorded_date",period.plusMonths(1).minusDays(1).toString(),"old_electricity_kwh",electricity,"new_electricity_kwh",nextElectricity,"old_water_m3",water,"new_water_m3",nextWater),f.owner(),201);
      latest=success(HttpMethod.POST,"/api/invoices/from-meter-reading",Map.of("contract_id",contract,"billing_period",period.toString(),"due_date",period.plusMonths(1).minusDays(1).toString()),f.owner(),201);
      if(index<4)success(HttpMethod.POST,"/api/invoices/"+latest.path("id").asText()+"/issue",Map.of("revision",0),f.owner(),200);
      electricity=nextElectricity;water=nextWater;
    }
    final String invoice=latest.path("id").asText();
    assertThat(success(HttpMethod.GET,route,null,f.tenant(),200).path("months").size()).isEqualTo(4);
    var ownerId=UUID.fromString(success(HttpMethod.GET,"/api/users/me",null,f.owner(),200).path("id").asText());
    var actor=new com.smartrent.identity.application.Actor(ownerId,com.smartrent.identity.domain.AccountRole.LANDLORD);
    var tx=new org.springframework.transaction.support.TransactionTemplate(transactions);
    tx.executeWithoutResult(status->{utilityInvoiceService.issue(actor,UUID.fromString(invoice),0L);status.setRollbackOnly();});
    assertThat(success(HttpMethod.GET,"/api/invoices/"+invoice,null,f.owner(),200).path("issue_state").asText()).isEqualTo("DRAFT");
    assertThat(utilityNoticeCount(invoice)).isZero();
    success(HttpMethod.POST,"/api/invoices/"+invoice+"/issue",Map.of("revision",0),f.owner(),200);
    success(HttpMethod.POST,"/api/invoices/"+invoice+"/issue",Map.of("revision",0),f.owner(),409);
    var data=success(HttpMethod.GET,route+"?months=1",null,f.tenant(),200);var current=data.path("months").get(0);
    assertThat(current.path("electricity").path("status").asText()).isEqualTo("HIGH_USAGE");
    assertThat(current.path("electricity").path("change_percent").asDouble()).isEqualTo(50);
    assertThat(current.path("water").path("status").asText()).isEqualTo("NORMAL");
    assertThat(utilityNoticeCount(invoice)).isEqualTo(1);
    var user=UUID.fromString(success(HttpMethod.GET,"/api/users/me",null,f.tenant(),200).path("id").asText());
    tx.executeWithoutResult(status->{utilityNotifications.once(user,UUID.fromString(invoice));utilityNotifications.once(user,UUID.fromString(invoice));});
    assertThat(utilityNoticeCount(invoice)).isEqualTo(1);
    // Ledger corrections affect money, never fabricate new meter consumption.
    String electricItem="";for(var x:latest.path("items"))if(x.path("category").asText().equals("ELECTRICITY"))electricItem=x.path("id").asText();
    success(HttpMethod.POST,"/api/invoices/"+invoice+"/adjustments",Map.of("item_id",electricItem,"submission_key",UUID.randomUUID(),"delta",-1,"reason","Correction fixture","revision",1),f.owner(),200);
    var corrected=success(HttpMethod.GET,route,null,f.tenant(),200).path("months").get(0);
    assertThat(corrected.path("adjusted").asBoolean()).isTrue();
    assertThat(corrected.path("electricity").path("quantity")).isEqualTo(current.path("electricity").path("quantity"));
    assertThat(corrected.path("electricity").path("amount").asLong()).isEqualTo(current.path("electricity").path("amount").asLong()-1);
    try(var connection=app();var statement=connection.prepareStatement("UPDATE invoices SET issue_state='VOID' WHERE contract_id=? AND billing_period=?")) {
      statement.setObject(1,UUID.fromString(contract));statement.setDate(2,java.sql.Date.valueOf(first.plusMonths(2)));statement.executeUpdate();
    }
    assertThat(success(HttpMethod.GET,route,null,f.tenant(),200).path("months").get(0).path("electricity").path("status").asText()).isEqualTo("INSUFFICIENT_HISTORY");
    try(var connection=app();var statement=connection.prepareStatement("UPDATE invoices SET issue_state='VOID' WHERE id=?")) {statement.setObject(1,UUID.fromString(invoice));statement.executeUpdate();}
    assertThat(success(HttpMethod.GET,route,null,f.tenant(),200).path("months").toString()).doesNotContain(invoice);
    success(HttpMethod.POST,route+"/ai-preview",Map.of("billing_period",first.plusMonths(4).toString()),f.tenant(),404);
  }
  private long utilityNoticeCount(String invoice)throws Exception {
    try(var connection=app();var statement=connection.prepareStatement("SELECT count(*) FROM notifications WHERE invoice_id=? AND type='UTILITY_USAGE_ALERT'")) {
      statement.setObject(1,UUID.fromString(invoice));try(var rows=statement.executeQuery()){rows.next();return rows.getLong(1);}
    }
  }

  private record Fixture(String owner, String tenant, String room, String profile) {}

  private Fixture fixture() throws Exception {
    String owner = login(DevelopmentAccount.LANDLORD_TWO),
        tenant = login(DevelopmentAccount.TENANT_TWO);
    String user = success(HttpMethod.GET, "/api/users/me", null, tenant, 200).path("id").asText();
    var response =
        call(
            HttpMethod.POST,
            "/api/tenant-profiles",
            Map.of("user_id", user, "full_name", "Synthetic Two"),
            owner);
    String profile;
    if (response.getStatusCode().value() == 201)
      profile = json.readTree(response.getBody()).path("id").asText();
    else {
      assertThat(response.getStatusCode().value()).isEqualTo(409);
      profile = "";
      for (var item :
          success(HttpMethod.GET, "/api/tenant-profiles", null, owner, 200).path("items"))
        if (item.path("user_id").asText().equals(user)) profile = item.path("id").asText();
      assertThat(profile).isNotBlank();
    }
    String property =
        success(
                HttpMethod.POST,
                "/api/properties",
                Map.of("name", "Concurrent fixture", "address", "Synthetic"),
                owner,
                201)
            .path("id")
            .asText();
    String room =
        success(
                HttpMethod.POST,
                "/api/properties/" + property + "/rooms",
                Map.of("room_code", UUID.randomUUID().toString()),
                owner,
                201)
            .path("id")
            .asText();
    return new Fixture(owner, tenant, room, profile);
  }

  private List<ResponseEntity<String>> parallel(
      java.util.concurrent.Callable<ResponseEntity<String>> task) throws Exception {
    var start = new java.util.concurrent.CountDownLatch(1);
    try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
      var a =
          pool.submit(
              () -> {
                start.await();
                return task.call();
              });
      var b =
          pool.submit(
              () -> {
                start.await();
                return task.call();
              });
      start.countDown();
      return List.of(
          a.get(15, java.util.concurrent.TimeUnit.SECONDS),
          b.get(15, java.util.concurrent.TimeUnit.SECONDS));
    }
  }

  @Test
  void concurrentReservationsBillsAndSubmissionRemainUnique() throws Exception {
    var f = fixture();
    var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
    var input =
        Map.of(
            "tenant_profile_id",
            f.profile(),
            "room_id",
            f.room(),
            "start_date",
            today.toString(),
            "end_date",
            today.plusMonths(1).toString());
    var results = parallel(() -> call(HttpMethod.POST, "/api/contracts", input, f.owner()));
    assertThat(results.stream().map(v -> v.getStatusCode().value()).sorted().toList())
        .containsExactly(201, 409);
    String contract =
        json.readTree(
                results.stream()
                    .filter(v -> v.getStatusCode().value() == 201)
                    .findFirst()
                    .orElseThrow()
                    .getBody())
            .path("id")
            .asText();
    markLegacyActive(contract);
    var bill =
        Map.of(
            "contract_id",
            contract,
            "billing_period",
            today.withDayOfMonth(1).toString(),
            "due_date",
            today.plusDays(1).toString(),
            "amount",
            100);
    var bills = parallel(() -> call(HttpMethod.POST, "/api/payments", bill, f.owner()));
    assertThat(bills.stream().map(v -> v.getStatusCode().value()).sorted().toList())
        .containsExactly(201, 409);
    var create =
        Map.of(
            "room_id",
            f.room(),
            "original_description",
            "Synthetic concurrent request",
            "submission_key",
            UUID.randomUUID().toString());
    var submissions =
        parallel(() -> call(HttpMethod.POST, "/api/maintenance-requests", create, f.tenant()));
    assertThat(submissions.stream().map(v -> v.getStatusCode().value()).sorted().toList())
        .containsExactly(200, 201);
    assertThat(json.readTree(submissions.get(0).getBody()).path("id").asText())
        .isEqualTo(json.readTree(submissions.get(1).getBody()).path("id").asText());
    assertThat(
            success(
                    HttpMethod.GET,
                    "/api/maintenance-requests?room_id=" + f.room(),
                    null,
                    f.tenant(),
                    200)
                .path("items")
                .size())
        .isEqualTo(1);
    String request = json.readTree(submissions.get(0).getBody()).path("id").asText();
    var transitions =
        parallel(
            () ->
                call(
                    HttpMethod.PATCH,
                    "/api/maintenance-requests/" + request + "/status",
                    Map.of("status", "PROCESSING"),
                    f.owner()));
    assertThat(transitions.stream().map(v -> v.getStatusCode().value()).sorted().toList())
        .containsExactly(200, 422);
  }

  @Test
  void cookieBasicMassAssignmentAndCorsCannotBypassAuthentication() throws Exception {
    var owner = login(DevelopmentAccount.LANDLORD_ONE);
    var headers = new HttpHeaders();
    headers.add("Cookie", "JSESSIONID=synthetic");
    assertThat(
            http.exchange(
                    "/api/users/me", HttpMethod.GET, new HttpEntity<>(null, headers), String.class)
                .getStatusCode()
                .value())
        .isEqualTo(401);
    headers.setBasicAuth("synthetic", "synthetic");
    assertThat(
            http.exchange(
                    "/api/users/me", HttpMethod.GET, new HttpEntity<>(null, headers), String.class)
                .getStatusCode()
                .value())
        .isEqualTo(401);
    success(
        HttpMethod.POST,
        "/api/properties",
        Map.of(
            "name", "Mass assignment", "address", "Synthetic", "owner_user_id", UUID.randomUUID()),
        owner,
        400);
    headers = new HttpHeaders();
    headers.setBearerAuth(owner);
    headers.setOrigin("http://localhost:5173");
    var allowed =
        http.exchange(
            "/api/users/me", HttpMethod.GET, new HttpEntity<>(null, headers), String.class);
    assertThat(allowed.getStatusCode().value()).isEqualTo(200);
    assertThat(allowed.getHeaders().getAccessControlAllowOrigin())
        .isEqualTo("http://localhost:5173");
    assertThat(allowed.getHeaders().getAccessControlAllowCredentials()).isFalse();
    headers.setOrigin("https://untrusted.example");
    var denied =
        http.exchange(
            "/api/users/me", HttpMethod.GET, new HttpEntity<>(null, headers), String.class);
    assertThat(denied.getStatusCode().value()).isEqualTo(403);
    assertThat(json.readTree(denied.getBody()).path("error").path("code").asText())
        .isEqualTo("FORBIDDEN");
  }

  @Test
  void inactiveAccountRejectsBothLoginAndPreviouslyIssuedToken() throws Exception {
    var token = login(DevelopmentAccount.TENANT_TWO);
    String email = DevelopmentAccount.TENANT_TWO.email();
    try (var c = app();
        var query = c.prepareStatement("UPDATE users SET is_active=? WHERE email=?")) {
      query.setBoolean(1, false);
      query.setString(2, email);
      query.executeUpdate();
      try {
        success(HttpMethod.GET, "/api/users/me", null, token, 401);
        var bad =
            http.postForEntity(
                "/api/auth/login",
                Map.of("email", email, "password", PASSWORDS.get(DevelopmentAccount.TENANT_TWO)),
                String.class);
        assertThat(bad.getStatusCode().value()).isEqualTo(401);
        assertThat(json.readTree(bad.getBody()).path("error").path("code").asText())
            .isEqualTo("UNAUTHENTICATED");
      } finally {
        query.setBoolean(1, true);
        query.executeUpdate();
      }
    }
  }

  @Autowired org.springframework.transaction.PlatformTransactionManager transactions;
  @Autowired org.springframework.context.ApplicationEventPublisher publisher;
  @Autowired com.smartrent.property.application.PropertyService propertyService;
  @Autowired com.smartrent.property.application.PropertyAccess propertyAccess;

  @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
  com.smartrent.notification.application.NotificationWriter notificationWriter;

  @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
  com.smartrent.notification.application.NotificationStreamService notificationStream;

  @Test
  void rollbackSuppressesNotificationAndDeliveryFailureCannotUndoBusinessCommit() throws Exception {
    var f = fixture();
    var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
    String contract =
        success(
                HttpMethod.POST,
                "/api/contracts",
                Map.of(
                    "room_id",
                    f.room(),
                    "tenant_profile_id",
                    f.profile(),
                    "start_date",
                    today.toString(),
                    "end_date",
                    today.plusDays(7).toString()),
                f.owner(),
                201)
            .path("id")
            .asText();
    UUID user =
        UUID.fromString(
            success(HttpMethod.GET, "/api/users/me", null, f.owner(), 200).path("id").asText());
    var actor =
        new com.smartrent.identity.application.Actor(
            user, com.smartrent.identity.domain.AccountRole.LANDLORD);
    var count =
        success(HttpMethod.GET, "/api/notifications", null, f.owner(), 200).path("items").size();
    var id = new java.util.concurrent.atomic.AtomicReference<UUID>();
    new org.springframework.transaction.support.TransactionTemplate(transactions)
        .executeWithoutResult(
            tx -> {
              id.set(propertyService.create(actor, "Rolled back", "Synthetic", null).id);
              publisher.publishEvent(
                  new com.smartrent.shared.application.BusinessNotice(
                      user, "CONTRACT_EVENT", "contract", UUID.fromString(contract)));
              tx.setRollbackOnly();
            });
    assertThatThrownBy(() -> propertyAccess.owned(id.get(), actor))
        .isInstanceOf(com.smartrent.shared.api.ApiFailure.class);
    assertThat(
            success(HttpMethod.GET, "/api/notifications", null, f.owner(), 200)
                .path("items")
                .size())
        .isEqualTo(count);
    org.mockito.Mockito.doThrow(new IllegalStateException("synthetic persistence failure")).when(notificationWriter).write(org.mockito.ArgumentMatchers.any());
    try {
      assertThatThrownBy(()->new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(tx->{
        id.set(propertyService.create(actor,"Must roll back","Synthetic",null).id);
        publisher.publishEvent(new com.smartrent.shared.application.BusinessNotice(user,"CONTRACT_EVENT","contract",UUID.fromString(contract)));
      })).isInstanceOf(RuntimeException.class);
      assertThatThrownBy(()->propertyAccess.owned(id.get(),actor)).isInstanceOf(com.smartrent.shared.api.ApiFailure.class);
    }finally{org.mockito.Mockito.reset(notificationWriter);}
    org.mockito.Mockito.doThrow(new IllegalStateException("synthetic broadcast failure")).when(notificationStream).broadcast(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());
    try {
      new org.springframework.transaction.support.TransactionTemplate(transactions).executeWithoutResult(tx->{
        id.set(propertyService.create(actor,"Committed despite stream failure","Synthetic",null).id);
        publisher.publishEvent(new com.smartrent.shared.application.BusinessNotice(user,"CONTRACT_EVENT","contract",UUID.fromString(contract)));
      });
      assertThat(propertyAccess.owned(id.get(),actor)).isNotNull();
      assertThat(success(HttpMethod.GET,"/api/notifications?page_size=100",null,f.owner(),200).path("items").toString()).contains(contract);
    }finally{org.mockito.Mockito.reset(notificationStream);}
  }

  @Test
  void contractPatchAndDeactivationRacesPreserveReservations() throws Exception {
    var f = fixture();
    var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
    String first =
        success(
                HttpMethod.POST,
                "/api/contracts",
                Map.of(
                    "room_id",
                    f.room(),
                    "tenant_profile_id",
                    f.profile(),
                    "start_date",
                    today.toString(),
                    "end_date",
                    today.plusDays(7).toString()),
                f.owner(),
                201)
            .path("id")
            .asText();
    try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
      var start = new java.util.concurrent.CountDownLatch(1);
      var patch =
          pool.submit(
              () -> {
                start.await();
                return call(
                    HttpMethod.PATCH,
                    "/api/contracts/" + first,
                    Map.of("end_date", today.plusDays(20).toString()),
                    f.owner());
              });
      var create =
          pool.submit(
              () -> {
                start.await();
                return call(
                    HttpMethod.POST,
                    "/api/contracts",
                    Map.of(
                        "room_id",
                        f.room(),
                        "tenant_profile_id",
                        f.profile(),
                        "start_date",
                        today.plusDays(10).toString(),
                        "end_date",
                        today.plusDays(30).toString()),
                    f.owner());
              });
      start.countDown();
      var results =
          List.of(
              patch.get(15, java.util.concurrent.TimeUnit.SECONDS),
              create.get(15, java.util.concurrent.TimeUnit.SECONDS));
      assertThat(results.stream().filter(v -> v.getStatusCode().is2xxSuccessful()).count())
          .isEqualTo(1);
      assertThat(results.stream().filter(v -> v.getStatusCode().value() == 409).count())
          .isEqualTo(1);
    }
    var terminate =
        parallel(
            () ->
                call(
                    HttpMethod.PATCH,
                    "/api/contracts/" + first,
                    Map.of("status", "TERMINATED"),
                    f.owner()));
    assertThat(terminate.stream().map(v -> v.getStatusCode().value()).sorted().toList())
        .containsExactly(422, 422);
    String property =
        success(HttpMethod.GET, "/api/rooms/" + f.room(), null, f.owner(), 200)
            .path("property_id")
            .asText();
    String room =
        success(
                HttpMethod.POST,
                "/api/properties/" + property + "/rooms",
                Map.of("room_code", "Race-deactivate"),
                f.owner(),
                201)
            .path("id")
            .asText();
    try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
      var start = new java.util.concurrent.CountDownLatch(1);
      var deactivate =
          pool.submit(
              () -> {
                start.await();
                return call(HttpMethod.DELETE, "/api/rooms/" + room, null, f.owner());
              });
      var create =
          pool.submit(
              () -> {
                start.await();
                return call(
                    HttpMethod.POST,
                    "/api/contracts",
                    Map.of(
                        "room_id",
                        room,
                        "tenant_profile_id",
                        f.profile(),
                        "start_date",
                        today.toString(),
                        "end_date",
                        today.plusDays(7).toString()),
                    f.owner());
              });
      start.countDown();
      var results =
          List.of(
              deactivate.get(15, java.util.concurrent.TimeUnit.SECONDS),
              create.get(15, java.util.concurrent.TimeUnit.SECONDS));
      assertThat(results.stream().filter(v -> v.getStatusCode().is2xxSuccessful()).count())
          .isEqualTo(1);
      assertThat(results.stream().filter(v -> v.getStatusCode().value() == 422).count())
          .isEqualTo(1);
    }
  }

  @Test
  void billingValidationUnknownFieldsAndPaginationAreEnforced() throws Exception {
    var f = fixture();
    var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
    String contract =
        success(
                HttpMethod.POST,
                "/api/contracts",
                Map.of(
                    "room_id",
                    f.room(),
                    "tenant_profile_id",
                    f.profile(),
                    "start_date",
                    today.toString(),
                    "end_date",
                    today.plusDays(7).toString()),
                f.owner(),
                201)
            .path("id")
            .asText();
    for (Object amount :
        List.of(-1, new java.math.BigDecimal("0.001"), new java.math.BigDecimal("10000000000")))
      success(
          HttpMethod.POST,
          "/api/payments",
          Map.of(
              "contract_id",
              contract,
              "billing_period",
              today.withDayOfMonth(1).toString(),
              "due_date",
              today.toString(),
              "amount",
              amount),
          f.owner(),
          400);
    success(
        HttpMethod.POST,
        "/api/payments",
        Map.of(
            "contract_id",
            contract,
            "billing_period",
            today.plusMonths(3).withDayOfMonth(1).toString(),
            "due_date",
            today.plusMonths(3).toString(),
            "amount",
            100),
        f.owner(),
        422);
    success(HttpMethod.GET, "/api/properties?page=0", null, f.owner(), 400);
    success(HttpMethod.GET, "/api/payments?page_size=101", null, f.owner(), 400);
    success(
        HttpMethod.PATCH, "/api/rooms/" + f.room(), Map.of("status", "OCCUPIED"), f.owner(), 400);
    success(
        HttpMethod.PATCH,
        "/api/tenant-profiles/" + f.profile(),
        Map.of("manager_landlord_id", UUID.randomUUID()),
        f.owner(),
        403);
    success(
        HttpMethod.POST,
        "/api/contracts",
        Map.of(
            "room_id",
            f.room(),
            "tenant_profile_id",
            f.profile(),
            "start_date",
            today.plusDays(3).toString(),
            "end_date",
            today.toString()),
        f.owner(),
        400);
    String property =
        success(HttpMethod.GET, "/api/rooms/" + f.room(), null, f.owner(), 200)
            .path("property_id")
            .asText();
    success(
        HttpMethod.PATCH,
        "/api/properties/" + property,
        Map.of("status", "INACTIVE"),
        f.owner(),
        422);
  }

  @Test
  void protectedResourceFamiliesRequireBearerBeforeInputValidation() {
    String id = UUID.randomUUID().toString();
    String[][] routes = {
      {"GET", "/api/users/me"},
      {"GET", "/api/properties"},
      {"POST", "/api/properties"},
      {"GET", "/api/properties/" + id},
      {"PATCH", "/api/properties/" + id},
      {"GET", "/api/properties/" + id + "/rooms"},
      {"POST", "/api/properties/" + id + "/rooms"},
      {"GET", "/api/rooms/" + id},
      {"PATCH", "/api/rooms/" + id},
      {"DELETE", "/api/rooms/" + id},
      {"GET", "/api/tenant-profiles"},
      {"POST", "/api/tenant-profiles"},
      {"GET", "/api/tenant-profiles/" + id},
      {"PATCH", "/api/tenant-profiles/" + id},
      {"GET", "/api/contracts"},
      {"POST", "/api/contracts"},
      {"GET", "/api/contracts/" + id},
      {"PATCH", "/api/contracts/" + id},
      {"GET", "/api/payments"},
      {"POST", "/api/payments"},
      {"GET", "/api/payments/" + id},
      {"PATCH", "/api/payments/" + id},
      {"GET", "/api/maintenance-requests"},
      {"POST", "/api/maintenance-requests"},
      {"POST", "/api/maintenance-requests/preview"},
      {"GET", "/api/maintenance-requests/" + id},
      {"PATCH", "/api/maintenance-requests/" + id + "/status"},
      {"POST", "/api/maintenance-requests/" + id + "/classify"},
      {"GET", "/api/notifications"},
      {"GET", "/api/notifications/" + id},
      {"PATCH", "/api/notifications/" + id},
      {"POST", "/api/ai-assistant/messages"}
    };
    var headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_JSON);
    for (var route : routes) {
      var response =
          http.exchange(
              route[1],
              HttpMethod.valueOf(route[0]),
              new HttpEntity<>(Map.of(), headers),
              String.class);
      assertThat(response.getStatusCode().value()).as("%s %s", route[0], route[1]).isEqualTo(401);
    }
  }

  @Test
  void unknownRoutesAndUnsupportedMethodsUseSafeErrors() throws Exception {
    String token = login(DevelopmentAccount.LANDLORD_ONE);
    success(HttpMethod.GET, "/api/no-such-resource", null, token, 404);
    success(HttpMethod.PUT, "/api/properties", Map.of(), token, 405);
  }

  @Test
  void futureContractDoesNotGrantTenancyAndCancellationPreservesDates() throws Exception {
    var f = fixture();
    var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
    var start = today.plusDays(1);
    var end = today.plusDays(7);
    String id =
        success(
                HttpMethod.POST,
                "/api/contracts",
                Map.of(
                    "room_id",
                    f.room(),
                    "tenant_profile_id",
                    f.profile(),
                    "start_date",
                    start.toString(),
                    "end_date",
                    end.toString()),
                f.owner(),
                201)
            .path("id")
            .asText();
    success(HttpMethod.GET, "/api/rooms/" + f.room(), null, f.tenant(), 404);
    success(
        HttpMethod.POST,
        "/api/maintenance-requests",
        Map.of(
            "room_id",
            f.room(),
            "original_description",
            "Future tenancy",
            "submission_key",
            UUID.randomUUID()),
        f.tenant(),
        422);
    success(
        HttpMethod.POST,
        "/api/contracts",
        Map.of(
            "room_id",
            f.room(),
            "tenant_profile_id",
            f.profile(),
            "start_date",
            end.toString(),
            "end_date",
            end.plusDays(2).toString()),
        f.owner(),
        409);
    try(var c=app();var q=c.prepareStatement("UPDATE contracts SET status='DRAFT',legacy_activation=false WHERE id=?")){q.setObject(1,UUID.fromString(id));q.executeUpdate();}
    var cancelled =
        success(
            HttpMethod.POST,
            "/api/contracts/" + id + "/lifecycle",
            Map.of("action", "CANCEL"),
            f.owner(),
            200);
    assertThat(cancelled.path("start_date").asText()).isEqualTo(start.toString());
    assertThat(cancelled.path("end_date").asText()).isEqualTo(end.toString());
    success(HttpMethod.PATCH, "/api/contracts/" + id, Map.of("status", "ACTIVE"), f.owner(), 422);
    success(HttpMethod.DELETE, "/api/rooms/" + f.room(), null, f.owner(), 204);
    success(HttpMethod.GET, "/api/contracts/" + id, null, f.tenant(), 200);
  }
  private JsonNode command(String token,String id,String action,Map<String,Object> values,int status)throws Exception{
    var body=new LinkedHashMap<String,Object>(values);body.put("submission_key",UUID.randomUUID());
    return success(HttpMethod.POST,"/api/contracts/"+id+"/operations"+action,body,token,status);
  }
  private void zeroReading(String owner,String room,String contract,java.time.LocalDate date)throws Exception{
    String property=success(HttpMethod.GET,"/api/rooms/"+room,null,owner,200).path("property_id").asText();
    success(HttpMethod.PUT,"/api/properties/"+property+"/tariffs",Map.of("electricity_rate",0,"water_rate",0,"internet_fee",0,"garbage_fee",0,"other_fees",0),owner,200);
    success(HttpMethod.POST,"/api/meter-readings",Map.of("room_id",room,"contract_id",contract,"billing_period",date.withDayOfMonth(1).toString(),"recorded_date",date.toString(),"old_electricity_kwh",0,"new_electricity_kwh",0,"old_water_m3",0,"new_water_m3",0),owner,201);
  }
  private void settleLegacyContract(String owner,String tenant,String room,String id,java.time.LocalDate date)throws Exception{
    zeroReading(owner,room,id,date);
    command(owner,id,"/checkout",Map.of("revision",0,"checkout_date",date.toString(),"refund_amount",0,"deduction_amount",0,"note","Hai bên bàn giao, không có cọc"),200);
    command(tenant,id,"/checkout/respond",Map.of("revision",0,"accept",true,"response","Đã kiểm tra"),200);
    command(owner,id,"/checkout/complete",Map.of("revision",0,"money_reference","Không có chênh lệch cọc"),200);
  }

  @Test void caseMessagesAppointmentsAreScopedVersionedAndRetrySafe()throws Exception{
    var f=fixture();var today=java.time.LocalDate.now();
    String id=success(HttpMethod.POST,"/api/contracts",Map.of("room_id",f.room(),"tenant_profile_id",f.profile(),"start_date",today.toString(),"end_date",today.plusMonths(1).toString()),f.owner(),201).path("id").asText();
    String base="/api/cases/contract/"+id;
    success(HttpMethod.GET,base,null,login(DevelopmentAccount.LANDLORD_ONE),404);
    success(HttpMethod.GET,base,null,login(DevelopmentAccount.TENANT_ONE),404);
    var message=Map.of("submission_key",UUID.randomUUID(),"body","Vui lòng kiểm tra ngày nhận phòng","revision",0);
    var responses=parallel(()->call(HttpMethod.POST,base+"/messages",message,f.owner()));
    assertThat(responses).allMatch(r->r.getStatusCode().value()==200);
    var thread=success(HttpMethod.GET,base,null,f.tenant(),200);
    assertThat(thread.path("messages").size()).isEqualTo(1);assertThat(thread.path("revision").asInt()).isEqualTo(1);
    success(HttpMethod.POST,base+"/messages",Map.of("submission_key",message.get("submission_key"),"body","Changed","revision",0),f.owner(),409);
    success(HttpMethod.POST,base+"/messages",Map.of("submission_key",UUID.randomUUID(),"body","Phản hồi","revision",0),f.tenant(),409);
    var start=java.time.Instant.now().plusSeconds(86400).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
    var appointment=Map.of("submission_key",UUID.randomUUID(),"starts_at",start.toString(),"ends_at",start.plusSeconds(3600).toString(),"note","Kiểm tra hiện trạng tại phòng","revision",1);
    thread=success(HttpMethod.POST,base+"/appointments",appointment,f.owner(),200);
    String appt=thread.path("appointments").get(0).path("id").asText();
    success(HttpMethod.POST,base+"/appointments/"+appt+"/response",Map.of("state","ACCEPTED","revision",2),f.owner(),403);
    thread=success(HttpMethod.POST,base+"/appointments/"+appt+"/response",Map.of("state","ACCEPTED","revision",2),f.tenant(),200);
    success(HttpMethod.POST,base+"/appointments/"+appt+"/response",Map.of("state","ACCEPTED","revision",2),f.tenant(),200);
    assertThat(thread.path("revision").asInt()).isEqualTo(3);
    success(HttpMethod.POST,base+"/read",Map.of("revision",3),f.tenant(),200);
    success(HttpMethod.GET,"/api/work-inbox",null,f.owner(),200);
    success(HttpMethod.POST,base+"/ai-preview",Map.of("purpose","EXPLAIN","question","Đọc hồ sơ khác"),f.owner(),403);
    success(HttpMethod.GET,"/api/media?target_type=CONTRACT&target_id="+id,null,login(DevelopmentAccount.TENANT_ONE),404);
  }

  @Test void maintenanceCompletionRejectionAndReopenPreserveHistoryAndRetryReceipts()throws Exception{
    var f=fixture();var today=java.time.LocalDate.now();
    success(HttpMethod.POST,"/api/contracts",Map.of("room_id",f.room(),"tenant_profile_id",f.profile(),"start_date",today.toString(),"end_date",today.plusMonths(1).toString()),f.owner(),201);
    var m=success(HttpMethod.POST,"/api/maintenance-requests",Map.of("room_id",f.room(),"original_description","Vòi rò nước tại bếp","submission_key",UUID.randomUUID()),f.tenant(),201);
    String base="/api/maintenance-requests/"+m.path("id").asText();
    success(HttpMethod.PATCH,base+"/status",Map.of("status","PROCESSING","revision",0,"submission_key",UUID.randomUUID()),f.owner(),200);
    success(HttpMethod.PATCH,base+"/status",Map.of("status","AWAITING_CONFIRMATION","revision",1),f.owner(),400);
    var outcome=Map.of("status","AWAITING_CONFIRMATION","revision",1,"completion_note","Đã thay gioăng và thử nước","submission_key",UUID.randomUUID());
    var result=parallel(()->call(HttpMethod.PATCH,base+"/status",outcome,f.owner()));assertThat(result).allMatch(r->r.getStatusCode().value()==200);
    success(HttpMethod.PATCH,base+"/status",Map.of("status","COMPLETED","revision",2),f.owner(),422);
    success(HttpMethod.PATCH,base+"/status",Map.of("status","PROCESSING","revision",2,"completion_note","Vẫn rò khi mở vòi","submission_key",UUID.randomUUID()),f.tenant(),200);
    success(HttpMethod.PATCH,base+"/status",Map.of("status","AWAITING_CONFIRMATION","revision",3,"completion_note","Đã thay vòi mới","submission_key",UUID.randomUUID()),f.owner(),200);
    var confirm=Map.of("status","COMPLETED","revision",4,"submission_key",UUID.randomUUID());
    m=success(HttpMethod.PATCH,base+"/status",confirm,f.tenant(),200);
    assertThat(m.path("completion_note").asText()).isEqualTo("Đã thay vòi mới");
    success(HttpMethod.PATCH,base+"/status",confirm,f.tenant(),200);
    success(HttpMethod.PATCH,base+"/status",Map.of("status","PROCESSING","revision",5,"completion_note","Rò lại sau khi sử dụng","submission_key",UUID.randomUUID()),f.tenant(),200);
    // Old successful command cannot undo the later reopen.
    assertThat(success(HttpMethod.PATCH,base+"/status",confirm,f.tenant(),200).path("status").asText()).isEqualTo("PROCESSING");
    assertThat(success(HttpMethod.GET,base+"/history",null,f.owner(),200).size()).isEqualTo(7);
    success(HttpMethod.GET,base+"/history",null,login(DevelopmentAccount.TENANT_ONE),404);
  }

  @Test void successorDepositTransferNeedsConsentSettledDebtAndDoesNotCountAsCash()throws Exception{
    var f=fixture();var today=java.time.LocalDate.now();var end=today.minusDays(1);var period=end.withDayOfMonth(1);
    String id=success(HttpMethod.POST,"/api/contracts",Map.of("room_id",f.room(),"tenant_profile_id",f.profile(),"start_date",period.toString(),"end_date",end.toString(),"monthly_rent",3100,"deposit_amount",500),f.owner(),201).path("id").asText();
    success(HttpMethod.POST,"/api/contracts/"+id+"/deposit",Map.of("amount",500),f.owner(),201);
    var renewal=command(f.owner(),id,"/renewal",Map.of("end_date",today.plusMonths(1).toString(),"monthly_rent",3200,"deposit_amount",300),200).path("renewal");
    String next=renewal.path("successor_id").asText();
    assertThat(success(HttpMethod.GET,"/api/work-inbox?page_size=100",null,f.tenant(),200).toString()).contains("phương án chuyển cọc");
    assertThat(success(HttpMethod.GET,"/api/contracts/"+next,null,f.owner(),200).path("start_date").asText()).isEqualTo(today.toString());
    assertThat(renewal.path("successor_status").asText()).isEqualTo("DRAFT");
    assertThat(renewal.path("can_confirm_transfer").asBoolean()).isFalse();
    String consentPath="/api/contracts/"+id+"/operations/renewal/confirm";
    var consent=Map.of("revision",0,"submission_key",UUID.randomUUID());
    success(HttpMethod.POST,consentPath,consent,null,401);
    success(HttpMethod.POST,consentPath,consent,login(DevelopmentAccount.TENANT_ONE),404);
    success(HttpMethod.POST,consentPath,consent,login(DevelopmentAccount.LANDLORD_ONE),404);
    var error=command(f.tenant(),id,"/renewal/confirm",Map.of("revision",0),422).path("error");
    assertThat(error.path("code").asText()).isEqualTo("RENEWAL_SIGNATURES_REQUIRED");
    assertThat(error.path("message").asText()).contains("hai bên ký");
    success(HttpMethod.POST,"/api/contracts/"+next+"/lifecycle",Map.of("action","REQUEST_CONFIRMATION"),f.owner(),200);
    success(HttpMethod.POST,"/api/contracts/"+next+"/sign",Map.of("signature","Synthetic owner"),f.owner(),200);
    renewal=success(HttpMethod.GET,"/api/contracts/"+next+"/operations",null,f.tenant(),200).path("renewal");
    assertThat(renewal.path("successor_status").asText()).isEqualTo("PENDING_CONFIRMATION");
    assertThat(renewal.path("can_confirm_transfer").asBoolean()).isFalse();
    command(f.tenant(),id,"/renewal/confirm",Map.of("revision",0),422);
    success(HttpMethod.POST,"/api/contracts/"+next+"/sign",Map.of("signature","Synthetic tenant"),f.tenant(),200);
    renewal=success(HttpMethod.GET,"/api/contracts/"+id+"/operations",null,f.tenant(),200).path("renewal");
    assertThat(renewal.path("successor_status").asText()).isEqualTo("CONFIRMED");
    assertThat(renewal.path("can_confirm_transfer").asBoolean()).isTrue();
    command(f.owner(),id,"/renewal/confirm",Map.of("revision",0),403);
    renewal=command(f.tenant(),id,"/renewal/confirm",Map.of("revision",0),200).path("renewal");
    assertThat(renewal.path("can_confirm_transfer").asBoolean()).isFalse();
    assertThat(renewal.path("tenant_confirmed_at").isNull()).isFalse();
    assertThat(success(HttpMethod.GET,"/api/work-inbox?page_size=100",null,f.owner(),200).toString()).contains("đối soát chuyển cọc");
    success(HttpMethod.POST,"/api/contracts/"+next+"/deposit",Map.of("amount",300),f.owner(),422);
    command(f.owner(),id,"/renewal/apply",Map.of("revision",1,"money_reference","Hoàn chênh lệch cọc thực tế"),422);
    zeroReading(f.owner(),f.room(),id,end);
    var bill=success(HttpMethod.POST,"/api/invoices/from-meter-reading",Map.of("contract_id",id,"billing_period",period.toString(),"due_date",end.toString()),f.owner(),201);
    bill=success(HttpMethod.POST,"/api/invoices/"+bill.path("id").asText()+"/issue",Map.of("revision",0),f.owner(),200);
    long amount=bill.path("outstanding").asLong();
    success(HttpMethod.POST,"/api/invoices/"+bill.path("id").asText()+"/receipts",Map.of("submission_key",UUID.randomUUID(),"amount",amount,"received_date",end.toString(),"method","CASH","reference","Thu phòng kỳ cũ","allocations",List.of(Map.of("item_id",bill.path("items").get(0).path("id").asText(),"amount",amount))),f.owner(),200);
    var apply=Map.of("revision",1,"money_reference","Đã hoàn chênh lệch cọc 200 đồng thực tế","submission_key",UUID.randomUUID());
    var applied=parallel(()->call(HttpMethod.POST,"/api/contracts/"+id+"/operations/renewal/apply",apply,f.owner()));assertThat(applied).allMatch(r->r.getStatusCode().value()==200);
    var data=success(HttpMethod.GET,"/api/contracts/"+id+"/operations",null,f.owner(),200);
    assertThat(data.path("deposit_transfers").size()).isEqualTo(1);assertThat(data.path("deposit_transfers").get(0).path("refund_amount").asLong()).isEqualTo(200);
    assertThat(success(HttpMethod.GET,"/api/contracts/"+next+"/deposit",null,f.tenant(),200).path("amount").asLong()).isEqualTo(300);
    assertThat(success(HttpMethod.GET,"/api/contracts/"+id,null,f.owner(),200).path("status").asText()).isEqualTo("TERMINATED");
    success(HttpMethod.POST,"/api/contracts/"+next+"/lifecycle",Map.of("action","CONFIRM_HANDOVER"),f.owner(),200);
    success(HttpMethod.POST,"/api/contracts/"+next+"/lifecycle",Map.of("action","CONFIRM_HANDOVER"),f.tenant(),200);
    success(HttpMethod.POST,"/api/contracts/"+next+"/lifecycle",Map.of("action","ACTIVATE"),f.owner(),200);
    try(var c=app();var q=c.prepareStatement("SELECT count(*) FROM invoice_receipts r JOIN invoices i ON i.id=r.invoice_id WHERE i.contract_id=?")){q.setObject(1,UUID.fromString(next));try(var r=q.executeQuery()){r.next();assertThat(r.getLong(1)).isZero();}}
  }


  @Test void confirmationRemindersCatchUpAfterDowntimeWithoutAutoClosing()throws Exception{
    var f=fixture();var today=java.time.LocalDate.now();
    success(HttpMethod.POST,"/api/contracts",Map.of("room_id",f.room(),"tenant_profile_id",f.profile(),"start_date",today.toString(),"end_date",today.plusMonths(1).toString()),f.owner(),201);
    String id=success(HttpMethod.POST,"/api/maintenance-requests",Map.of("room_id",f.room(),"original_description","Thiết bị giả lập cần kiểm tra","submission_key",UUID.randomUUID()),f.tenant(),201).path("id").asText();
    success(HttpMethod.PATCH,"/api/maintenance-requests/"+id+"/status",Map.of("status","PROCESSING"),f.owner(),200);
    success(HttpMethod.PATCH,"/api/maintenance-requests/"+id+"/status",Map.of("status","AWAITING_CONFIRMATION","revision",1,"completion_note","Đã kiểm tra và sửa"),f.owner(),200);
    try(var c=java.sql.DriverManager.getConnection(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword());var q=c.prepareStatement("UPDATE maintenance_status_history SET created_at=CURRENT_TIMESTAMP-interval '49 hours' WHERE request_id=? AND status='AWAITING_CONFIRMATION'")){q.setObject(1,UUID.fromString(id));q.executeUpdate();}
    reminderScheduler.checkAt(today);reminderScheduler.checkAt(today);
    try(var c=app();var q=c.prepareStatement("SELECT count(*) FROM notifications WHERE maintenance_request_id=? AND dedup_key IS NOT NULL")){q.setObject(1,UUID.fromString(id));try(var r=q.executeQuery()){r.next();assertThat(r.getLong(1)).isEqualTo(2);}}
    assertThat(success(HttpMethod.GET,"/api/maintenance-requests/"+id,null,f.owner(),200).path("status").asText()).isEqualTo("AWAITING_CONFIRMATION");
    assertThat(success(HttpMethod.GET,"/api/work-inbox?page_size=100",null,f.owner(),200).toString()).contains("48 giờ");
  }

  private record TechnicianSession(String id, String token) {}

  private TechnicianSession technician(String owner) throws Exception {
    String email="technician-"+UUID.randomUUID()+"@smartrent.test", password=UUID.randomUUID().toString();
    var view=success(HttpMethod.POST,"/api/technicians/provision",Map.of("email",email,"password",password,"full_name","Thợ giả lập"),owner,201);
    assertThat(view.toString()).doesNotContain(password,"password_hash","access_token");
    var login=http.postForEntity("/api/auth/login",Map.of("email",email,"password",password),String.class);
    assertThat(login.getStatusCode().value()).isEqualTo(200);
    var session=json.readTree(login.getBody());
    assertThat(session.path("user").path("role").asText()).isEqualTo("TECHNICIAN");
    return new TechnicianSession(view.path("id").asText(),session.path("access_token").asText());
  }

  private String repair(Fixture f) throws Exception {
    var today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
    success(HttpMethod.POST,"/api/contracts",Map.of("room_id",f.room(),"tenant_profile_id",f.profile(),"start_date",today.toString(),"end_date",today.plusMonths(1).toString()),f.owner(),201);
    String id=success(HttpMethod.POST,"/api/maintenance-requests",Map.of("room_id",f.room(),"original_description","Sửa vòi nước giả lập","submission_key",UUID.randomUUID()),f.tenant(),201).path("id").asText();
    success(HttpMethod.PATCH,"/api/maintenance-requests/"+id+"/status",Map.of("status","PROCESSING","revision",0),f.owner(),200);
    return id;
  }

  @Test void technicianThreeRoleJourneyPreservesIsolationReviewEvidenceAndRevocation() throws Exception {
    var f=fixture();String id=repair(f),base="/api/maintenance-requests/"+id,job="/api/technician-jobs/"+id;
    var a=technician(f.owner());var b=technician(f.owner());var foreign=technician(login(DevelopmentAccount.LANDLORD_ONE));
    success(HttpMethod.GET,job,null,a.token(),404);
    success(HttpMethod.POST,base+"/assignment",Map.of("technician_id",foreign.id(),"instructions","Sai chủ quản","revision",1,"submission_key",UUID.randomUUID()),f.owner(),404);
    var assign=Map.of("technician_id",a.id(),"instructions","Kiểm tra lúc 9 giờ","revision",1,"submission_key",UUID.randomUUID());
    var assignment=success(HttpMethod.POST,base+"/assignment",assign,f.owner(),200);
    assertThat(success(HttpMethod.POST,base+"/assignment",assign,f.owner(),200).path("id")).isEqualTo(assignment.path("id"));
    assertThat(success(HttpMethod.GET,job,null,a.token(),200).toString()).doesNotContain("tenant_profile_id","monthly_rent","ai_summary");
    success(HttpMethod.GET,job,null,b.token(),404);success(HttpMethod.GET,job,null,foreign.token(),404);
    success(HttpMethod.GET,base,null,a.token(),403);
    for(String path:List.of("/api/invoices","/api/payments","/api/contracts","/api/tenant-profiles","/api/rooms/"+f.room(),"/api/work-inbox","/api/analytics/financial","/api/cases/maintenance_request/"+id))
      success(HttpMethod.GET,path,null,a.token(),403);
    success(HttpMethod.POST,base+"/status",Map.of("status","COMPLETED"),a.token(),403);
    success(HttpMethod.POST,base+"/classify",Map.of(),a.token(),403);
    success(HttpMethod.POST,"/api/technicians/provision",Map.of(),a.token(),403);
    var body=new org.springframework.util.LinkedMultiValueMap<String,Object>();
    body.add("target_type","MAINTENANCE");body.add("target_id",id);
    body.add("file",new org.springframework.core.io.ByteArrayResource(Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jS1sAAAAASUVORK5CYII=")){
      @Override public String getFilename(){return "repair.png";}
    });
    var headers=new HttpHeaders();headers.setBearerAuth(a.token());headers.setContentType(MediaType.MULTIPART_FORM_DATA);
    var uploaded=http.exchange("/api/media/upload",HttpMethod.POST,new HttpEntity<>(body,headers),String.class);
    assertThat(uploaded.getStatusCode().value()).isEqualTo(201);
    String image=json.readTree(uploaded.getBody()).path("id").asText();
    assertThat(call(HttpMethod.GET,"/api/media/"+image,null,b.token()).getStatusCode().value()).isEqualTo(404);
    success(HttpMethod.GET,"/api/media/"+image,null,f.tenant(),404);
    assertThat(success(HttpMethod.GET,"/api/media?target_type=MAINTENANCE&target_id="+id,null,f.tenant(),200).size()).isZero();
    success(HttpMethod.GET,base+"/assignment",null,f.tenant(),403);
    var report=Map.of("repair_amount",0,"kind","RESULT","description","Đã thay gioăng","revision",2,"submission_key",UUID.randomUUID(),"media_ids",List.of(image));
    var repeated=parallel(()->call(HttpMethod.POST,job+"/work-reports",report,a.token()));
    assertThat(repeated).allSatisfy(r->assertThat(r.getStatusCode().value()).isEqualTo(201));
    String reportId=json.readTree(repeated.getFirst().getBody()).path("id").asText();
    assertThat(json.readTree(repeated.getLast().getBody()).path("id").asText()).isEqualTo(reportId);
    assertThat(success(HttpMethod.GET,base,null,f.owner(),200).path("status").asText()).isEqualTo("PROCESSING");
    success(HttpMethod.DELETE,"/api/media/"+image,null,f.owner(),422);
    success(HttpMethod.DELETE,"/api/media/"+image,null,a.token(),403);
    success(HttpMethod.GET,base+"/work-reports",null,f.tenant(),403);
    var review=Map.of("decision","APPROVED","reason","Đã kiểm tra, đề nghị người thuê xác nhận","revision",3,"submission_key",UUID.randomUUID());
    var approval=parallel(()->call(HttpMethod.POST,base+"/work-reports/"+reportId+"/review",review,f.owner()));
    assertThat(approval).allSatisfy(r->assertThat(r.getStatusCode().value()).isEqualTo(200));
    assertThat(success(HttpMethod.GET,base,null,f.owner(),200).path("status").asText()).isEqualTo("AWAITING_CONFIRMATION");
    assertThat(success(HttpMethod.GET,base+"/work-logs",null,f.tenant(),200).path("items").size()).isEqualTo(1);
    assertThat(call(HttpMethod.GET,"/api/media/"+image,null,f.tenant()).getStatusCode().value()).isEqualTo(200);
    assertThat(success(HttpMethod.GET,base+"/work-reports",null,f.owner(),200).path("items").get(0).path("media_ids").get(0).asText()).isEqualTo(image);
    success(HttpMethod.PATCH,base+"/status",Map.of("status","COMPLETED","revision",4),f.tenant(),200);
    success(HttpMethod.GET,job,null,a.token(),404);
    assertThat(call(HttpMethod.GET,"/api/media/"+image,null,a.token()).getStatusCode().value()).isEqualTo(404);
    success(HttpMethod.PATCH,base+"/status",Map.of("status","PROCESSING","revision",5,"completion_note","Cần kiểm tra thêm"),f.tenant(),200);
    success(HttpMethod.GET,job,null,a.token(),404);
    var reassigned=Map.of("technician_id",b.id(),"instructions","Xử lý yêu cầu mở lại","revision",6,"submission_key",UUID.randomUUID());
    success(HttpMethod.POST,base+"/assignment",reassigned,f.owner(),200);
    success(HttpMethod.GET,job,null,b.token(),200);success(HttpMethod.GET,job,null,a.token(),404);
    success(HttpMethod.POST,"/api/technicians/"+b.id()+"/disable",Map.of("revision",0),login(DevelopmentAccount.LANDLORD_ONE),404);
    success(HttpMethod.POST,"/api/technicians/"+b.id()+"/disable",Map.of("revision",0),f.owner(),200);
    success(HttpMethod.POST,"/api/technicians/"+b.id()+"/disable",Map.of("revision",0),f.owner(),200);
    success(HttpMethod.GET,"/api/users/me",null,b.token(),401);
    assertThat(call(HttpMethod.GET,base+"/assignment",null,f.owner()).getBody()).isEqualTo("null");
    try(var c=app();var s=c.createStatement()){
      assertThatThrownBy(()->s.execute("UPDATE maintenance_work_reports SET description='changed' WHERE id='"+reportId+"'")).isInstanceOf(java.sql.SQLException.class);
      assertThatThrownBy(()->s.execute("DELETE FROM maintenance_report_reviews WHERE report_id='"+reportId+"'")).isInstanceOf(java.sql.SQLException.class);
    }
  }

  @Test void technicianAssignmentRacesAndRejectedReportsCannotChangeWorkflowWithoutReview() throws Exception {
    var f=fixture();String id=repair(f),base="/api/maintenance-requests/"+id,job="/api/technician-jobs/"+id;var t=technician(f.owner());
    var assign=Map.of("technician_id",t.id(),"instructions","Kiểm tra","revision",1,"submission_key",UUID.randomUUID());
    var attempts=parallel(()->call(HttpMethod.POST,base+"/assignment",assign,f.owner()));
    assertThat(attempts).allSatisfy(r->assertThat(r.getStatusCode().value()).isEqualTo(200));
    success(HttpMethod.POST,base+"/assignment",Map.of("technician_id",t.id(),"instructions","Khác nội dung","revision",1,"submission_key",assign.get("submission_key")),f.owner(),409);
    var result=success(HttpMethod.POST,job+"/work-reports",Map.of("repair_amount",0,"kind","RESULT","description","Đã thử","revision",2,"submission_key",UUID.randomUUID()),t.token(),201);
    String report=result.path("id").asText();
    success(HttpMethod.POST,base+"/work-reports/"+report+"/review",Map.of("decision","REJECTED","reason","Cần kiểm tra dưới tải","revision",3,"submission_key",UUID.randomUUID()),f.owner(),200);
    assertThat(success(HttpMethod.GET,base,null,f.owner(),200).path("status").asText()).isEqualTo("PROCESSING");
    assertThat(success(HttpMethod.GET,base+"/work-logs",null,f.tenant(),200).path("items").size()).isZero();
    success(HttpMethod.POST,job+"/work-reports",Map.of("kind","PROGRESS","description","Đang thử lại","revision",3,"submission_key",UUID.randomUUID()),t.token(),409);
    success(HttpMethod.POST,base+"/assignment/revoke",Map.of("revision",4,"submission_key",UUID.randomUUID()),f.owner(),204);
    success(HttpMethod.POST,job+"/work-reports",Map.of("repair_amount",0,"kind","RESULT","description","Không còn được giao","revision",5,"submission_key",UUID.randomUUID()),t.token(),404);
    try(var c=app();var statement=c.prepareStatement("SELECT count(*) FROM maintenance_assignments WHERE request_id=? AND ended_at IS NULL")){
      statement.setObject(1,UUID.fromString(id));try(var rows=statement.executeQuery()){rows.next();assertThat(rows.getInt(1)).isZero();}
    }
  }

  @Test void technicianConflictingCommandsAndInvalidEvidenceRollbackAtomically() throws Exception {
    var f=fixture();String id=repair(f),base="/api/maintenance-requests/"+id,job="/api/technician-jobs/"+id;var t=technician(f.owner());
    var attempts=parallel(()->call(HttpMethod.POST,base+"/assignment",Map.of("technician_id",t.id(),"instructions","Kiểm tra","revision",1,"submission_key",UUID.randomUUID()),f.owner()));
    assertThat(attempts.stream().map(r->r.getStatusCode().value()).sorted().toList()).containsExactly(200,409);
    UUID key=UUID.randomUUID();
    success(HttpMethod.POST,job+"/work-reports",Map.of("repair_amount",0,"kind","RESULT","description","Ảnh không hợp lệ","revision",2,"submission_key",key,"media_ids",List.of(UUID.randomUUID())),t.token(),404);
    assertThat(success(HttpMethod.GET,job+"/work-reports",null,t.token(),200).path("items").size()).isZero();
    assertThat(success(HttpMethod.GET,base,null,f.owner(),200).path("workflow_revision").asLong()).isEqualTo(2);
    var result=success(HttpMethod.POST,job+"/work-reports",Map.of("repair_amount",0,"kind","RESULT","description","Đã kiểm tra","revision",2,"submission_key",key),t.token(),201);
    String report=result.path("id").asText();
    var reviews=parallel(()->call(HttpMethod.POST,base+"/work-reports/"+report+"/review",Map.of("decision","APPROVED","reason","Xác minh","revision",3,"submission_key",UUID.randomUUID()),f.owner()));
    assertThat(reviews.stream().map(r->r.getStatusCode().value()).sorted().toList()).containsExactly(200,409);
    assertThat(success(HttpMethod.GET,base+"/work-logs",null,f.tenant(),200).path("items").size()).isEqualTo(1);
    success(HttpMethod.PATCH,base+"/status",Map.of("status","PROCESSING","revision",4,"completion_note","Cần xử lý tiếp"),f.tenant(),200);
    success(HttpMethod.GET,job,null,t.token(),404);
    assertThat(success(HttpMethod.GET,base,null,f.owner(),200).path("status").asText()).isEqualTo("PROCESSING");
  }

  private Map<String,Object> repairPaymentInput(Map<String,?> body,String field,Object value) {
    var changed=new HashMap<String,Object>(body);changed.put(field,value);return changed;
  }

  private String repairQr(String token,String id) throws Exception {
    var bytes=new java.io.ByteArrayOutputStream();
    com.google.zxing.client.j2se.MatrixToImageWriter.writeToStream(
        new com.google.zxing.qrcode.QRCodeWriter().encode("synthetic-repair-receiving-account",com.google.zxing.BarcodeFormat.QR_CODE,240,240),"PNG",bytes);
    var body=new org.springframework.util.LinkedMultiValueMap<String,Object>();
    body.add("target_type","MAINTENANCE");body.add("target_id",id);
    body.add("file",new org.springframework.core.io.ByteArrayResource(bytes.toByteArray()) {
      @Override public String getFilename(){return "synthetic-receiving-qr.png";}
    });
    var headers=new HttpHeaders();headers.setBearerAuth(token);headers.setContentType(MediaType.MULTIPART_FORM_DATA);
    var uploaded=http.exchange("/api/media/upload",HttpMethod.POST,new HttpEntity<>(body,headers),String.class);
    assertThat(uploaded.getStatusCode().value()).isEqualTo(201);
    return json.readTree(uploaded.getBody()).path("id").asText();
  }

  @Test void repairPaymentRequiresTenantAcceptanceAndRecordsOneImmutableTransfer() throws Exception {
    var f=fixture();String id=repair(f),base="/api/maintenance-requests/"+id,job="/api/technician-jobs/"+id;
    var t=technician(f.owner());var other=technician(f.owner());
    success(HttpMethod.POST,base+"/assignment",Map.of("technician_id",t.id(),"instructions","Kiểm tra synthetic","revision",1,"submission_key",UUID.randomUUID()),f.owner(),200);
    String qr=repairQr(t.token(),id);
    var report=success(HttpMethod.POST,job+"/work-reports",Map.of("kind","RESULT","description","Đã thay van synthetic","repair_amount",250000,"payment_qr_media_id",qr,"revision",2,"submission_key",UUID.randomUUID()),t.token(),201);
    String reportId=report.path("id").asText(),pay=base+"/repair-payments/"+reportId+"/confirm";
    success(HttpMethod.POST,job+"/work-reports",Map.of("kind","PROGRESS","description","Không được công khai QR như ảnh sửa chữa","media_ids",List.of(qr),"revision",3,"submission_key",UUID.randomUUID()),t.token(),400);
    var data=Map.of("revision",5,"submission_key",UUID.randomUUID(),"transfer_reference","SYNTHETIC-TRANSFER-01","note","Đã đối chiếu","confirmed",true);
    success(HttpMethod.PATCH,base+"/status",Map.of("status","AWAITING_CONFIRMATION","revision",3,"completion_note","Không được bỏ qua duyệt báo cáo"),f.owner(),422);
    success(HttpMethod.POST,pay,repairPaymentInput(data,"revision",3),f.owner(),422);
    success(HttpMethod.POST,base+"/work-reports/"+reportId+"/review",Map.of("decision","APPROVED","reason","Đã xem kết quả","revision",3,"submission_key",UUID.randomUUID()),f.owner(),200);
    success(HttpMethod.POST,pay,repairPaymentInput(data,"revision",4),f.owner(),422);
    success(HttpMethod.GET,base+"/repair-payments",null,f.tenant(),403);
    success(HttpMethod.GET,base+"/repair-payments",null,t.token(),403);
    success(HttpMethod.GET,base+"/repair-payments",null,login(DevelopmentAccount.LANDLORD_ONE),404);
    success(HttpMethod.GET,"/api/media/"+qr,null,f.tenant(),404);
    success(HttpMethod.DELETE,"/api/media/"+qr,null,f.owner(),422);
    assertThat(success(HttpMethod.GET,"/api/technician-repair-payments",null,other.token(),200).path("items")).isEmpty();
    success(HttpMethod.PATCH,base+"/status",Map.of("status","COMPLETED","revision",4,"completion_note","Đã thử, không còn rò"),f.tenant(),200);
    var ready=success(HttpMethod.GET,base+"/repair-payments",null,f.owner(),200).path("items").get(0);
    assertThat(ready.path("status").asText()).isEqualTo("READY_TO_PAY");
    assertThat(ready.path("tenant_feedback").path("note").asText()).isEqualTo("Đã thử, không còn rò");
    success(HttpMethod.POST,pay,data,f.tenant(),403);success(HttpMethod.POST,pay,data,t.token(),403);
    success(HttpMethod.POST,pay,data,login(DevelopmentAccount.LANDLORD_ONE),404);
    success(HttpMethod.POST,pay,repairPaymentInput(data,"confirmed",false),f.owner(),400);
    success(HttpMethod.POST,pay,repairPaymentInput(data,"revision",4),f.owner(),409);
    var parallel=parallel(()->call(HttpMethod.POST,pay,data,f.owner()));
    assertThat(parallel).allSatisfy(r->assertThat(r.getStatusCode().value()).isEqualTo(200));
    assertThat(json.readTree(parallel.getFirst().getBody()).path("receipt").path("amount").asLong()).isEqualTo(250000);
    success(HttpMethod.POST,pay,repairPaymentInput(data,"note","Thay đổi nội dung"),f.owner(),409);
    success(HttpMethod.POST,pay,repairPaymentInput(data,"submission_key",UUID.randomUUID()),f.owner(),409);
    success(HttpMethod.GET,job,null,t.token(),404);
    var summary=success(HttpMethod.GET,"/api/technician-repair-payments",null,t.token(),200).path("items").get(0);
    assertThat(summary.path("status").asText()).isEqualTo("PAID");
    assertThat(summary.path("payment_qr_media_id").isNull()).isTrue();
    assertThat(summary.path("tenant_feedback").isNull()).isTrue();
    assertThat(summary.toString()).doesNotContain("tenant_profile_id","address","room_code","Đã thử, không còn rò");
    success(HttpMethod.PATCH,base+"/status",Map.of("status","PROCESSING","revision",5,"completion_note","Kiểm tra lại sau thanh toán"),f.tenant(),200);
    // A lost-response retry still reads the original receipt after a later reopen.
    assertThat(success(HttpMethod.POST,pay,data,f.owner(),200).path("status").asText()).isEqualTo("PAID");
    try(var c=app();var s=c.createStatement()) {
      assertThatThrownBy(()->s.execute("UPDATE repair_payment_receipts SET amount=1 WHERE report_id='"+reportId+"'")).isInstanceOf(java.sql.SQLException.class);
      assertThatThrownBy(()->s.execute("DELETE FROM repair_payment_receipts WHERE report_id='"+reportId+"'")).isInstanceOf(java.sql.SQLException.class);
      try(var rows=s.executeQuery("SELECT count(*) FROM repair_payment_receipts WHERE report_id='"+reportId+"'")){rows.next();assertThat(rows.getInt(1)).isEqualTo(1);}
    }
    var notices=success(HttpMethod.GET,"/api/notifications?page_size=100",null,t.token(),200);
    assertThat(notices.toString()).contains("REPAIR_PAYMENT_RECORDED");
  }

  @Test void repairPaymentRejectsInvalidCostsForeignQrAndNeverPaysAnOldAcceptanceCycle() throws Exception {
    var f=fixture();String id=repair(f),base="/api/maintenance-requests/"+id,job="/api/technician-jobs/"+id;var t=technician(f.owner());
    success(HttpMethod.POST,base+"/assignment",Map.of("technician_id",t.id(),"instructions","Kiểm tra","revision",1,"submission_key",UUID.randomUUID()),f.owner(),200);
    String qr=repairQr(t.token(),id);
    var body=new HashMap<String,Object>(Map.of("kind","RESULT","description","Đã xử lý","revision",2,"submission_key",UUID.randomUUID()));
    success(HttpMethod.POST,job+"/work-reports",body,t.token(),400);
    for(Object amount:List.of(-1,1.5,1000000000000L)) {
      body.put("repair_amount",amount);body.put("payment_qr_media_id",qr);
      success(HttpMethod.POST,job+"/work-reports",body,t.token(),400);
    }
    body.put("repair_amount",100000);body.remove("payment_qr_media_id");
    success(HttpMethod.POST,job+"/work-reports",body,t.token(),400);
    body.put("payment_qr_media_id",UUID.randomUUID());
    success(HttpMethod.POST,job+"/work-reports",body,t.token(),404);
    body.put("payment_qr_media_id",repairQr(f.owner(),id));
    success(HttpMethod.POST,job+"/work-reports",body,t.token(),404);
    assertThat(success(HttpMethod.GET,job+"/work-reports",null,t.token(),200).path("items")).isEmpty();
    body.put("payment_qr_media_id",qr);
    String report=success(HttpMethod.POST,job+"/work-reports",body,t.token(),201).path("id").asText();
    success(HttpMethod.POST,base+"/work-reports/"+report+"/review",Map.of("decision","APPROVED","reason","Đề nghị nghiệm thu","revision",3,"submission_key",UUID.randomUUID()),f.owner(),200);
    success(HttpMethod.PATCH,base+"/status",Map.of("status","PROCESSING","revision",4,"completion_note","Vẫn rò nước"),f.tenant(),200);
    var rejected=success(HttpMethod.GET,base+"/repair-payments",null,f.owner(),200).path("items").get(0);
    assertThat(rejected.path("status").asText()).isEqualTo("SUPERSEDED");
    assertThat(rejected.path("tenant_feedback").path("note").asText()).isEqualTo("Vẫn rò nước");
    success(HttpMethod.POST,base+"/repair-payments/"+report+"/confirm",Map.of("revision",5,"submission_key",UUID.randomUUID(),"transfer_reference","blocked","confirmed",true),f.owner(),422);
    success(HttpMethod.PATCH,base+"/status",Map.of("status","AWAITING_CONFIRMATION","revision",5,"completion_note","Chủ trọ tự sửa tiếp"),f.owner(),200);
    success(HttpMethod.PATCH,base+"/status",Map.of("status","COMPLETED","revision",6),f.tenant(),200);
    success(HttpMethod.POST,base+"/repair-payments/"+report+"/confirm",Map.of("revision",7,"submission_key",UUID.randomUUID(),"transfer_reference","blocked-later-cycle","confirmed",true),f.owner(),422);
  }

  @Test void repairPaymentCompetingConfirmationsCannotRecordTwoTransfers() throws Exception {
    var f=fixture();String id=repair(f),base="/api/maintenance-requests/"+id,job="/api/technician-jobs/"+id;var t=technician(f.owner());
    success(HttpMethod.POST,base+"/assignment",Map.of("technician_id",t.id(),"instructions","Kiểm tra","revision",1,"submission_key",UUID.randomUUID()),f.owner(),200);
    String qr=repairQr(t.token(),id);
    String report=success(HttpMethod.POST,job+"/work-reports",Map.of("kind","RESULT","description","Hoàn tất","revision",2,"submission_key",UUID.randomUUID(),"repair_amount",100000,"payment_qr_media_id",qr),t.token(),201).path("id").asText();
    success(HttpMethod.POST,base+"/work-reports/"+report+"/review",Map.of("decision","APPROVED","reason","Đã kiểm tra","revision",3,"submission_key",UUID.randomUUID()),f.owner(),200);
    success(HttpMethod.PATCH,base+"/status",Map.of("status","COMPLETED","revision",4),f.tenant(),200);
    var results=parallel(()->call(HttpMethod.POST,base+"/repair-payments/"+report+"/confirm",Map.of("revision",5,"submission_key",UUID.randomUUID(),"transfer_reference","SYNTHETIC-RACE","confirmed",true),f.owner()));
    assertThat(results.stream().map(r->r.getStatusCode().value()).sorted().toList()).containsExactly(200,409);
  }

  @Test void repairPaymentQrCannotReuseRepairEvidenceAlreadyVisibleToTenant() throws Exception {
    var f=fixture();String id=repair(f),base="/api/maintenance-requests/"+id,job="/api/technician-jobs/"+id;var t=technician(f.owner());
    success(HttpMethod.POST,base+"/assignment",Map.of("technician_id",t.id(),"instructions","Kiểm tra","revision",1,"submission_key",UUID.randomUUID()),f.owner(),200);
    String image=repairQr(t.token(),id);
    success(HttpMethod.POST,job+"/work-reports",Map.of("kind","PROGRESS","description","Ảnh công việc","media_ids",List.of(image),"revision",2,"submission_key",UUID.randomUUID()),t.token(),201);
    success(HttpMethod.POST,job+"/work-reports",Map.of("kind","RESULT","description","Hoàn tất","repair_amount",100000,"payment_qr_media_id",image,"revision",3,"submission_key",UUID.randomUUID()),t.token(),400);
    assertThat(success(HttpMethod.GET,base,null,f.owner(),200).path("workflow_revision").asLong()).isEqualTo(3);
  }
}
