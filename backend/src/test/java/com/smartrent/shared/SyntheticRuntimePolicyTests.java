package com.smartrent.shared;

import com.smartrent.shared.application.SyntheticRuntimePolicy;
import com.smartrent.aiintegration.application.*;
import javax.sql.DataSource;
import java.sql.*;
import java.time.Clock;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SyntheticRuntimePolicyTests {
 @Test void unapprovedRealDataDeniesAllProviderOperations() {
  var ds=mock(DataSource.class);
  var policy=new SyntheticRuntimePolicy("real",false,ds);
  var provider=mock(AiProvider.class);
  var gateway=new AiGateway(provider,Clock.systemUTC(),policy);
  assertThatThrownBy(()->gateway.classify(UUID.randomUUID(),"Nội dung")).isInstanceOf(com.smartrent.shared.api.ApiFailure.class);
  assertThatThrownBy(()->gateway.advice(UUID.randomUUID(),"Câu hỏi","{}")).isInstanceOf(com.smartrent.shared.api.ApiFailure.class);
  assertThatThrownBy(()->gateway.answer(UUID.randomUUID(),"Câu hỏi","{}")).isInstanceOf(com.smartrent.shared.api.ApiFailure.class);
  assertThat(policy.enabled()).isFalse();
  assertThat(policy.dataMode()).isEqualTo("real");
  verifyNoInteractions(provider,ds);
 }
 @Test void approvedRealDataUsesProviderWithoutChangingDatabaseMode() {
  var ds=mock(DataSource.class);
  var policy=new SyntheticRuntimePolicy("real",true,ds);
  var provider=mock(AiProvider.class);
  var answer=new AiProvider.CaseAdvice("ACKNOWLEDGE",List.of(),List.of(),false);
  when(provider.advice("Câu hỏi","{}")).thenReturn(answer);
  assertThat(new AiGateway(provider,Clock.systemUTC(),policy).advice(UUID.randomUUID(),"Câu hỏi","{}")).isEqualTo(answer);
  assertThat(policy.enabled()).isTrue();
  assertThat(policy.dataMode()).isEqualTo("real");
  verifyNoInteractions(ds);
 }
 @Test void syntheticModeStillChecksActualDatabaseName() throws Exception {
  var ds=mock(DataSource.class);var c=mock(Connection.class);var q=mock(Statement.class);var r=mock(ResultSet.class);
  when(ds.getConnection()).thenReturn(c);when(c.createStatement()).thenReturn(q);
  when(q.executeQuery("SELECT current_database()")).thenReturn(r);
  when(r.getString(1)).thenReturn("smartrent");
  assertThatThrownBy(()->new SyntheticRuntimePolicy("synthetic",true,ds)).isInstanceOf(IllegalStateException.class);
  when(r.getString(1)).thenReturn("smartrent_operations_synthetic");
  var policy=new SyntheticRuntimePolicy("synthetic",false,ds);
  assertThat(policy.enabled()).isTrue();assertThat(policy.dataMode()).isEqualTo("synthetic");
 }
 @Test void unknownModeFailsClosed() {
  assertThatThrownBy(()->new SyntheticRuntimePolicy("unknown",true,mock(DataSource.class))).isInstanceOf(IllegalStateException.class);
 }
}
