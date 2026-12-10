package com.smartrent;

import static org.assertj.core.api.Assertions.assertThat;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import org.testcontainers.containers.PostgreSQLContainer;

/** Called after browser writes stop. All source and restore data live in one disposable container. */
final class SyntheticRecoveryDrill {
  static void run(PostgreSQLContainer<?> db, Path media) throws Exception {
    long started = System.nanoTime();
    boolean requireRepairEvidence = !"0".equals(System.getenv("SMARTRENT_RECOVERY_REQUIRE_REPAIR_EVIDENCE"));
    String restored = "smartrent_recovery_synthetic";
    check(db.execInContainer("pg_dump", "-U", db.getUsername(), "-Fc", "-f", "/tmp/pilot.dump", db.getDatabaseName()).getExitCode());
    check(db.execInContainer("createdb", "-U", db.getUsername(), restored).getExitCode());
    check(db.execInContainer("pg_restore", "-U", db.getUsername(), "--exit-on-error", "-d", restored, "/tmp/pilot.dump").getExitCode());
    int tables=0; long rows=0;
    try(var source=DriverManager.getConnection(db.getJdbcUrl(),db.getUsername(),db.getPassword());
        var target=DriverManager.getConnection(db.getJdbcUrl().replace("/"+db.getDatabaseName(),"/"+restored),db.getUsername(),db.getPassword());
        var s=source.createStatement();var names=s.executeQuery("SELECT tablename FROM pg_tables WHERE schemaname='public' ORDER BY tablename")) {
      while(names.next()) {
        String table=names.getString(1);
        // Database-owned identifiers only; no user input enters SQL.
        String query="SELECT row_to_json(t)::text FROM \""+table+"\" t ORDER BY row_to_json(t)::text";
        List<String> before=read(source,query), after=read(target,query);
        assertThat(after).as("restored table %s",table).containsExactlyElementsOf(before);
        rows+=before.size();tables++;
      }
      assertThat(read(target,"SELECT max(version::int)::text FROM flyway_schema_history WHERE success AND version IS NOT NULL")).containsExactly("34");
      if (requireRepairEvidence)
        assertThat(read(target,"SELECT count(*)::text FROM maintenance_work_reports")).doesNotContain("0");
    }
    Path copy=Files.createTempDirectory("smartrent-restored-media-");int files=0;
    try(var paths=Files.walk(media)) {
      for(Path file:paths.filter(Files::isRegularFile).toList()) {
        Path destination=copy.resolve(media.relativize(file));Files.createDirectories(destination.getParent());
        Files.copy(file,destination);assertThat(Files.readAllBytes(destination)).isEqualTo(Files.readAllBytes(file));files++;
      }
    } finally {delete(copy);}
    if (requireRepairEvidence)
      assertThat(files).as("repair evidence included in media recovery").isPositive();
    System.out.printf("SYNTHETIC_RECOVERY_PASS tables=%d rows=%d media_files=%d elapsed_ms=%d%n",tables,rows,files,(System.nanoTime()-started)/1_000_000);
  }
  private static List<String> read(Connection connection,String query)throws SQLException {
    var values=new ArrayList<String>();try(var s=connection.createStatement();var r=s.executeQuery(query)){while(r.next())values.add(r.getString(1));}return values;
  }
  private static void check(int result){assertThat(result).isZero();}
  static void delete(Path dir)throws Exception {if(Files.exists(dir))try(var paths=Files.walk(dir)){for(var p:paths.sorted(Comparator.reverseOrder()).toList())Files.delete(p);}}
}
