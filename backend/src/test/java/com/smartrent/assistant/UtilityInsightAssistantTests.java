package com.smartrent.assistant;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartrent.assistant.application.UtilityInsightAssistant;
import com.smartrent.analytics.application.UtilityInsightsService;
import com.smartrent.analytics.domain.UtilityInsightPolicy.Metric;
import com.smartrent.aiintegration.application.*;
import com.smartrent.identity.application.Actor;
import com.smartrent.identity.domain.AccountRole;
import com.smartrent.shared.api.ApiFailure;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
class UtilityInsightAssistantTests {
 @Test void authorizedContextHasOnlyNumericFactsAndReferencesAreValidated()throws Exception {
  var actor=new Actor(UUID.randomUUID(),AccountRole.TENANT);var contract=UUID.randomUUID();var period=LocalDate.of(2026,5,1);
  var source=mock(UtilityInsightsService.class);var provider=mock(AiProvider.class);
  var metric=new Metric(BigDecimal.TEN,BigDecimal.ONE,BigDecimal.TEN,period,period.plusDays(1),1L,BigDecimal.TEN,BigDecimal.ONE,BigDecimal.valueOf(900),BigDecimal.ZERO,"HIGH_USAGE");
  when(source.tenantInsights(actor,contract,12)).thenReturn(new UtilityInsightsService.Insights(contract,50,3,List.of(new UtilityInsightsService.Month(UUID.randomUUID(),period,metric,metric,BigDecimal.ONE,BigDecimal.ONE,BigDecimal.TEN,false))));
  var response=new AiProvider.UtilityAdvice("Cần kiểm tra, chưa thể xác nhận rò rỉ.",List.of(),List.of("Đối chiếu chỉ số"),List.of(),List.of(period.toString()),false);
  when(provider.utilityAdvice(anyString())).thenReturn(response);
  var assistant=new UtilityInsightAssistant(source,new AiGateway(provider,Clock.systemUTC()),new ObjectMapper().findAndRegisterModules());
  assertThat(assistant.preview(actor,contract,period)).isEqualTo(response);
  var incomplete=new Metric(BigDecimal.TEN,BigDecimal.ONE,BigDecimal.TEN,null,null,null,null,null,null,null,"INSUFFICIENT_HISTORY");
  when(source.tenantInsights(actor,contract,12)).thenReturn(new UtilityInsightsService.Insights(contract,50,3,List.of(new UtilityInsightsService.Month(UUID.randomUUID(),period,incomplete,incomplete,BigDecimal.ONE,BigDecimal.ONE,BigDecimal.TEN,false))));
  assertThat(assistant.preview(actor,contract,period).requiresMoreInformation()).isTrue();
  var captured=org.mockito.ArgumentCaptor.forClass(String.class);verify(provider,times(2)).utilityAdvice(captured.capture());
  assertThat(captured.getValue()).doesNotContain(contract.toString(),actor.id().toString(),"tenant_profile","receipt","password","proof");
  when(provider.utilityAdvice(anyString())).thenReturn(new AiProvider.UtilityAdvice("Summary",List.of(),List.of(),List.of(),List.of("2000-01-01"),false));
  assertThatThrownBy(()->assistant.preview(actor,contract,period)).isInstanceOfSatisfying(ApiFailure.class,e->assertThat(e.status()).isEqualTo(502));
  when(provider.utilityAdvice(anyString())).thenThrow(new AiUnavailable());
  assertThatThrownBy(()->assistant.preview(actor,contract,period)).isInstanceOfSatisfying(ApiFailure.class,e->assertThat(e.status()).isEqualTo(503));
 }
 @Test void denialHappensBeforeProviderEgress(){
  var actor=new Actor(UUID.randomUUID(),AccountRole.TENANT);var source=mock(UtilityInsightsService.class);var gateway=mock(AiGateway.class);var contract=UUID.randomUUID();
  when(source.tenantInsights(actor,contract,12)).thenThrow(ApiFailure.missing());
  assertThatThrownBy(()->new UtilityInsightAssistant(source,gateway,new ObjectMapper()).preview(actor,contract,LocalDate.of(2026,5,1))).isInstanceOf(ApiFailure.class);
  verifyNoInteractions(gateway);
 }
 @Test void callerLimitAppliesToUtilityAdvice(){
  var p=mock(AiProvider.class);var actor=UUID.randomUUID();var g=new AiGateway(p,Clock.systemUTC());
  when(p.utilityAdvice(anyString())).thenReturn(new AiProvider.UtilityAdvice("Summary",List.of(),List.of(),List.of(),List.of("2026-05-01"),false));
  for(int i=0;i<5;i++)g.utilityAdvice(actor,"{}",Set.of("2026-05-01"),"2026-05-01");
  assertThatThrownBy(()->g.utilityAdvice(actor,"{}",Set.of("2026-05-01"),"2026-05-01")).isInstanceOfSatisfying(ApiFailure.class,e->assertThat(e.status()).isEqualTo(429));
  verify(p,times(5)).utilityAdvice(anyString());
 }
}
