package com.smartrent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartrent.identity.application.DevelopmentAccount;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.utility.*;

/** Explicit opt-in runtime for real HTTP/browser acceptance. Never connects to retained data. */
@EnabledIfEnvironmentVariable(named="SMARTRENT_RUNTIME_HARNESS",matches="1")
@Testcontainers @ActiveProfiles("test")
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
 "smartrent.dev-accounts.enabled=true","SMARTRENT_DEV_ASSIGNMENTS_ENABLED=true",
 "SMARTRENT_DATA_MODE=synthetic","SMARTRENT_GEMINI_ENABLED=${SMARTRENT_LIVE_EVAL:false}","SMARTRENT_GEMINI_MODEL=gemma-4-26b-a4b-it",
 "SMARTRENT_CORS_ORIGINS=http://127.0.0.1:5174","smartrent.reminders.initial-delay-ms=3600000"})
public class InternalRuntimeHarness {
 static final Path MEDIA=temporaryMedia();
 static Path temporaryMedia(){try{return Files.createTempDirectory("smartrent-pilot-media-");}catch(Exception e){throw new IllegalStateException(e);}}
 static final String APP=UUID.randomUUID().toString(),MIGRATION=UUID.randomUUID().toString();
 static final Map<DevelopmentAccount,String> PASSWORDS=new EnumMap<>(DevelopmentAccount.class);
 static {for(var account:DevelopmentAccount.values())PASSWORDS.put(account,UUID.randomUUID().toString());}
 @Container static final PostgreSQLContainer<?> DB=new PostgreSQLContainer<>(DockerImageName.parse("postgres:17.11-bookworm@sha256:3645570cccdfa447589da9f57dd740faa29b30938e861289a5574b6ca6b03826").asCompatibleSubstituteFor("postgres"));
 static {
  DB.withDatabaseName("smartrent_operations_synthetic").withUsername("smartrent_admin").withPassword(UUID.randomUUID().toString())
  .withEnv("DB_PASSWORD",APP).withEnv("DB_MIGRATION_PASSWORD",MIGRATION)
  .withCopyFileToContainer(MountableFile.forHostPath(Path.of("..","infra","postgres","01-roles.sh").toAbsolutePath()),"/docker-entrypoint-initdb.d/01-roles.sh");
 }
 @DynamicPropertySource static void properties(DynamicPropertyRegistry r){
  TestJwtKeys.configure(r);r.add("spring.datasource.url",DB::getJdbcUrl);r.add("spring.datasource.username",()->"smartrent_app");r.add("spring.datasource.password",()->APP);
  r.add("spring.flyway.url",DB::getJdbcUrl);r.add("spring.flyway.user",()->"smartrent_migrator");r.add("spring.flyway.password",()->MIGRATION);r.add("spring.flyway.placeholders.applicationRole",()->"smartrent_app");
  r.add("SMARTRENT_UPLOAD_DIR",()->MEDIA.toString());
  PASSWORDS.forEach((a,p)->r.add(a.passwordVariable(),()->p));
 }
 @LocalServerPort int port;@Autowired ObjectMapper json;
 @Autowired com.smartrent.notification.application.NotificationStreamService streams;
 @Test void serveUntilExplicitStopFile()throws Exception{
  Path dir=Path.of("..",".local").toAbsolutePath();Files.createDirectories(dir);
  var accounts=new LinkedHashMap<String,Object>();PASSWORDS.forEach((a,p)->accounts.put(a.name(),Map.of("email",a.email(),"password",p)));
  Path configuration=dir.resolve("operations-runtime.json"),stop=dir.resolve("operations-runtime.stop");
  Files.deleteIfExists(stop);
  Path temporary=Files.createTempFile(dir,"operations-runtime-",".json",PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
  Files.writeString(temporary,json.writeValueAsString(Map.of("base_url","http://127.0.0.1:"+port,"accounts",accounts,"data_mode","synthetic")));
  Files.move(temporary,configuration,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
  try {
  System.out.println("Synthetic operations runtime ready; configuration is in ignored .local/operations-runtime.json");
  long deadline=System.nanoTime()+java.time.Duration.ofHours(2).toNanos();
  while(!Files.exists(stop)&&System.nanoTime()<deadline)Thread.sleep(1000);
  if(!Files.exists(stop))throw new IllegalStateException("Acceptance runtime expired before explicit stop.");
  if("1".equals(System.getenv("SMARTRENT_RECOVERY_DRILL")))SyntheticRecoveryDrill.run(DB,MEDIA);
  } finally {streams.shutdown();Files.deleteIfExists(configuration);Files.deleteIfExists(stop);SyntheticRecoveryDrill.delete(MEDIA);}

 }
}
