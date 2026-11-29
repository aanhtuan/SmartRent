package com.smartrent;

import static org.assertj.core.api.Assertions.*;
import com.fasterxml.jackson.databind.*;
import com.smartrent.aiintegration.application.AiProvider;
import com.smartrent.aiintegration.domain.Classification;
import com.smartrent.identity.application.DevelopmentAccount;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.test.context.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.utility.*;

@Testcontainers
@ActiveProfiles("test")
@Import(RealDataAiAccessTests.Fakes.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
 "smartrent.dev-accounts.enabled=true", "SMARTRENT_DEV_ASSIGNMENTS_ENABLED=true",
 "SMARTRENT_DATA_MODE=real", "SMARTRENT_AI_REAL_DATA_APPROVED=true",
 "SMARTRENT_GEMINI_ENABLED=true", "SMARTRENT_GEMINI_MODEL=gemma-4-26b-a4b-it",
 "GEMINI_API_KEY=not-a-real-provider-key"})
class RealDataAiAccessTests {
 static final String APP=UUID.randomUUID().toString(), MIGRATION=UUID.randomUUID().toString();
 static final Map<DevelopmentAccount,String> PASSWORDS=new EnumMap<>(DevelopmentAccount.class);
 static {for(var a:DevelopmentAccount.values()) PASSWORDS.put(a,UUID.randomUUID().toString());}
 @Container static final PostgreSQLContainer<?> DB=new PostgreSQLContainer<>(DockerImageName.parse(
 "postgres:17.11-bookworm@sha256:3645570cccdfa447589da9f57dd740faa29b30938e861289a5574b6ca6b03826").asCompatibleSubstituteFor("postgres"));
 static {
 DB.withDatabaseName("smartrent_real_policy_test").withUsername("smartrent_admin").withPassword(UUID.randomUUID().toString())
 .withEnv("DB_PASSWORD",APP).withEnv("DB_MIGRATION_PASSWORD",MIGRATION)
 .withCopyFileToContainer(MountableFile.forHostPath(Path.of("..","infra","postgres","01-roles.sh").toAbsolutePath()),"/docker-entrypoint-initdb.d/01-roles.sh");
 }
 @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
  TestJwtKeys.configure(r);
  r.add("spring.datasource.url",DB::getJdbcUrl);r.add("spring.datasource.username",()->"smartrent_app");r.add("spring.datasource.password",()->APP);
  r.add("spring.flyway.url",DB::getJdbcUrl);r.add("spring.flyway.user",()->"smartrent_migrator");r.add("spring.flyway.password",()->MIGRATION);
  r.add("spring.flyway.placeholders.applicationRole",()->"smartrent_app");
  PASSWORDS.forEach((a,p)->r.add(a.passwordVariable(),()->p));
 }
 @Autowired TestRestTemplate http; @Autowired ObjectMapper json; @Autowired Fakes fakes;
 @org.springframework.boot.test.context.TestConfiguration static class Fakes {
  final AtomicInteger calls=new AtomicInteger();
  @Bean @Primary AiProvider provider() {return new AiProvider() {
   public Classification classify(String text) {throw new AssertionError("Unexpected classification");}
   public Answer answer(String question,String context) {throw new AssertionError("Unexpected general answer");}
   public CaseAdvice advice(String question,String context) {
    calls.incrementAndGet();
    assertThat(context).contains("3100000").doesNotContain("Private bank reference", "private@example.test");
    return new CaseAdvice("REVIEW_CONTRACT",List.of(),List.of(),false);
   }
  };}
 }
 JsonNode call(HttpMethod method,String url,String token,Object body,int status)throws Exception {
  var h=new HttpHeaders();if(token!=null)h.setBearerAuth(token);h.setContentType(MediaType.APPLICATION_JSON);
  var r=http.exchange(url,method,new HttpEntity<>(body,h),String.class);
  assertThat(r.getStatusCode().value()).as(url+": "+r.getBody()).isEqualTo(status);
  return r.getBody()==null?json.nullNode():json.readTree(r.getBody());
 }
 String login(DevelopmentAccount a)throws Exception {return call(HttpMethod.POST,"/api/auth/login",null,Map.of("email",a.email(),"password",PASSWORDS.get(a)),200).path("access_token").asText();}
 @Test void approvedRealDatabaseContextRemainsScopedToOwnerAndTenant()throws Exception {
  var owner=login(DevelopmentAccount.LANDLORD_ONE);var stranger=login(DevelopmentAccount.LANDLORD_TWO);
  var unrelatedTenant=login(DevelopmentAccount.TENANT_TWO);
  var profile=call(HttpMethod.POST,"/api/tenant-profiles/provision",owner,Map.of("email","renter.real.policy@smartrent.test","password",UUID.randomUUID().toString(),"full_name","Người thuê kiểm thử"),201);
  var property=call(HttpMethod.POST,"/api/properties",owner,Map.of("name","Nhà kiểm thử","address","Địa chỉ kiểm thử"),201);
  var room=call(HttpMethod.POST,"/api/properties/"+property.path("id").asText()+"/rooms",owner,Map.of("room_code","P-REAL"),201);
  var contract=call(HttpMethod.POST,"/api/contracts",owner,Map.of("room_id",room.path("id").asText(),"tenant_profile_id",profile.path("id").asText(),"start_date","2026-11-01","end_date","2026-11-30","monthly_rent",3100000,"deposit_amount",500000,"payment_day",5,"terms","Liên hệ private@example.test để xem điều khoản."),201);
  var caps=call(HttpMethod.GET,"/api/runtime-capabilities",owner,null,200);
  assertThat(caps.path("ai_enabled").asBoolean()).isTrue();assertThat(caps.path("data_mode").asText()).isEqualTo("real");
  String url="/api/cases/contract/"+contract.path("id").asText()+"/ai-preview";
  var body=Map.of("purpose","EXPLAIN","question","Giải thích hợp đồng");
  var result=call(HttpMethod.POST,url,owner,body,200);
  assertThat(result.path("state").asText()).isEqualTo("AVAILABLE");
  assertThat(result.path("facts").asText()).contains("3100000");
  for(var token:List.of(stranger,unrelatedTenant))call(HttpMethod.POST,url,token,body,404);
  call(HttpMethod.POST,url,null,body,401);
  assertThat(fakes.calls.get()).isEqualTo(1);
 }
}
