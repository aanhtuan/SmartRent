package com.smartrent.assistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartrent.aiintegration.application.*;
import com.smartrent.assistant.application.ContextAssistant;
import com.smartrent.contract.application.*;
import com.smartrent.contract.domain.Contract;
import com.smartrent.coordination.application.*;
import com.smartrent.identity.application.Actor;
import com.smartrent.identity.domain.AccountRole;
import com.smartrent.maintenance.application.MaintenanceQueries;
import com.smartrent.payment.application.InvoiceService;
import com.smartrent.shared.api.ApiFailure;
import com.smartrent.shared.application.SyntheticRuntimePolicy;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;

class ContextAssistantTests {
  final UUID id = UUID.randomUUID(), message = UUID.randomUUID();
  final Actor actor = new Actor(UUID.randomUUID(), AccountRole.TENANT);
  CaseAccess access;
  ContractAccess contracts;
  CaseService cases;
  AiGateway ai;
  SyntheticRuntimePolicy policy;
  ContextAssistant assistant;
  ContractOperationQueries operations;
  InvoiceService invoices;

  @BeforeEach
  void setup() {
    access = mock(CaseAccess.class);
    contracts = mock(ContractAccess.class);
    cases = mock(CaseService.class);
    ai = mock(AiGateway.class);
    policy = mock(SyntheticRuntimePolicy.class);
    operations = mock(ContractOperationQueries.class);
    invoices = mock(InvoiceService.class);
    when(operations.renewal(any())).thenReturn(null);
    when(ai.minimized(anyString())).thenAnswer(i -> i.getArgument(0));
    assistant =
        new ContextAssistant(
            access,
            cases,
            contracts,
            operations,
            mock(MaintenanceQueries.class),
            invoices,
            ai,
            policy,
            new ObjectMapper().findAndRegisterModules());
    var c = new Contract();
    c.id = id;
    c.startDate = java.time.LocalDate.parse("2026-11-01");
    c.endDate = java.time.LocalDate.parse("2026-11-30");
    c.monthlyRent = 3100000L;
    c.depositAmount = 500000L;
    c.paymentDay = 5;
    c.status = "ACTIVE";
    c.updatedAt = Instant.parse("2026-11-01T00:00:00Z");
    c.terms = "Tiền phòng theo ngày thực tế.";
    when(contracts.visible(id, actor)).thenReturn(c);
    when(cases.view(actor, "contract", id, 1, 50))
        .thenReturn(
            Map.of(
                "revision",
                2,
                "messages",
                List.of(Map.of("id", message, "body", "Xin kiểm tra vòi nước."))));
  }

  @Test
  void invoiceProviderContextExcludesProofsReferencesAndPersonalFields() {
    when(invoices.view(id, actor)).thenReturn(Map.of(
        "total", 3100000L, "paid", 0L, "outstanding", 3100000L, "refund_due", 0L,
        "revision", 1, "due_date", "2026-11-05",
        "tenant_name", "Private tenant", "proofs", List.of(Map.of("note", "Private bank details")),
        "receipts", List.of(Map.of("reference", "Private reference")),
        "items", List.of(Map.of("category", "RENT", "amount", 3100000L, "label", "Private label"))));
    when(cases.view(actor, "invoice", id, 1, 50)).thenReturn(Map.of("revision", 1, "messages", List.of()));
    when(ai.advice(eq(actor.id()), anyString(), anyString()))
        .thenReturn(new AiProvider.CaseAdvice("REVIEW_INVOICE", List.of(), List.of(), false));
    var response = assistant.preview(actor, "invoice", id, "EXPLAIN", "Giải thích tiền thuê");
    var context = org.mockito.ArgumentCaptor.forClass(String.class);
    verify(ai).advice(eq(actor.id()), anyString(), context.capture());
    assertThat(context.getValue()).contains("3100000", "RENT")
        .doesNotContain("Private", "proofs", "receipts", "tenant_name");
    assertThat(response.get("facts").toString()).contains("3100000");
  }

  @Test
  void renewalFactsAreComparedFromAuthorizedSourcesAndMissingValuesAreExplicit() {
    var nextId = UUID.randomUUID();
    var next = new Contract();
    next.id = nextId;
    next.startDate = java.time.LocalDate.parse("2026-12-01");
    next.endDate = java.time.LocalDate.parse("2027-11-30");
    next.monthlyRent = 3300000L;
    next.depositAmount = 600000L;
    next.terms = "Điều khoản kỳ mới.";
    when(contracts.visible(nextId, actor)).thenReturn(next);
    when(operations.renewal(id)).thenReturn(Map.of("previous_id", id, "successor_id", nextId));
    when(ai.advice(eq(actor.id()), anyString(), anyString()))
        .thenReturn(new AiProvider.CaseAdvice("REVIEW_CONTRACT", List.of(), List.of(), false));
    var facts =
        assistant
            .preview(actor, "contract", id, "EXPLAIN", "So sánh kỳ mới")
            .get("facts")
            .toString();
    assertThat(facts).contains("3100000 / 3300000", "500000 / 600000", "đã thay đổi", "2026-12-01");
    var providerContext=org.mockito.ArgumentCaptor.forClass(String.class);
    verify(ai).advice(eq(actor.id()),anyString(),providerContext.capture());
    assertThat(providerContext.getValue()).contains("\"rent_change\":200000", "\"deposit_change\":100000",
        "\"previous_duration_days\":30", "\"successor_duration_days\":365", "\"duration_change_days\":335");
    var old = contracts.visible(id, actor);
    old.depositAmount = null;
    old.paymentDay = null;
    assertThat(
            assistant
                .preview(actor, "contract", id, "EXPLAIN", "Thông tin thiếu")
                .get("facts")
                .toString())
        .contains("chưa có dữ liệu")
        .doesNotContain("null");
  }

  @Test
  void deniesUnauthorizedContextBeforeProvider() {
    when(access.visible(actor, "contract", id)).thenThrow(ApiFailure.missing());
    assertThatThrownBy(
            () -> assistant.preview(actor, "contract", id, "SUMMARY", "Xem dữ liệu khác"))
        .isInstanceOf(ApiFailure.class);
    verifyNoInteractions(ai, contracts, cases);
    assertThatThrownBy(() -> assistant.sourceVersion(actor,"contract",id)).isInstanceOf(ApiFailure.class);
    verifyNoInteractions(ai, contracts, cases);
  }

  @Test void sourceVersionTracksRelatedContractChangesWithoutCallingProvider() {
    var nextId=UUID.randomUUID();var next=new Contract();next.id=nextId;next.monthlyRent=3300000L;
    next.startDate=java.time.LocalDate.parse("2026-12-01");next.endDate=java.time.LocalDate.parse("2027-11-30");
    when(contracts.visible(nextId,actor)).thenReturn(next);
    when(operations.renewal(id)).thenReturn(Map.of("previous_id",id,"successor_id",nextId));
    var before=assistant.sourceVersion(actor,"contract",id);
    next.monthlyRent=3400000L;
    assertThat(assistant.sourceVersion(actor,"contract",id)).isNotEqualTo(before);
    assertThat(before).containsOnlyKeys("source_version");
    verify(ai,never()).advice(any(),anyString(),anyString());
  }

  @Test void utilityComparisonUsesOnlyTheExactPreviousMonthAndKeepsTheAlertBaselineSeparate() {
    var billing=mock(com.smartrent.payment.application.InvoiceInsightFacts.class);
    var utilities=mock(com.smartrent.analytics.application.UtilityInsightsService.class);
    var json=new ObjectMapper().findAndRegisterModules();
    var service=new ContextAssistant(access,cases,contracts,operations,mock(MaintenanceQueries.class),invoices,ai,policy,json,billing,utilities);
    var contract=UUID.randomUUID();var previousId=UUID.randomUUID();var period=java.time.LocalDate.parse("2026-11-01");
    when(invoices.view(id,actor)).thenReturn(Map.of("contract_id",contract,"billing_period",period));
    when(billing.snapshot(actor,id)).thenReturn(Map.of("total",3100000,"paid",0,"outstanding",3100000,"refund_due",0,"revision",1,"previous_invoice_id",previousId));
    when(cases.view(actor,"invoice",id,1,50)).thenReturn(Map.of("messages",List.of(),"revision",1));
    var now=new com.smartrent.analytics.domain.UtilityInsightPolicy.Metric(new java.math.BigDecimal("150"),new java.math.BigDecimal("4000"),java.math.BigDecimal.ZERO,null,null,31L,null,null,null,null,"HIGH_USAGE");
    var before=new com.smartrent.analytics.domain.UtilityInsightPolicy.Metric(new java.math.BigDecimal("100"),new java.math.BigDecimal("3500"),java.math.BigDecimal.ZERO,null,null,30L,null,null,null,null,"NORMAL");
    var current=new com.smartrent.analytics.application.UtilityInsightsService.Month(id,period,now,now,java.math.BigDecimal.ZERO,java.math.BigDecimal.ZERO,java.math.BigDecimal.ZERO,false);
    var prior=new com.smartrent.analytics.application.UtilityInsightsService.Month(previousId,period.minusMonths(1),before,before,java.math.BigDecimal.ZERO,java.math.BigDecimal.ZERO,java.math.BigDecimal.ZERO,false);
    when(utilities.caseInsights(actor,contract,period)).thenReturn(new com.smartrent.analytics.application.UtilityInsightsService.Insights(contract,50,3,List.of(current,prior)));
    when(ai.advice(any(),anyString(),anyString())).thenReturn(new AiProvider.CaseAdvice("REVIEW_INVOICE",List.of(),List.of(),false));
    var result=service.preview(actor,"invoice",id,"EXPLAIN","So sánh tháng trước");
    String facts=result.get("fact_items").toString();
    assertThat(facts).contains("electricity_comparison.quantity_change", "value=50", "electricity_comparison.unit_rate_change", "value=500", "measurement_days_change", "value=1");
    var priorFacts=((List<?>)result.get("fact_items")).stream().map(x->(Map<?,?>)x).filter(x->x.get("id").toString().startsWith("previous_electricity.")).toList();
    assertThat(priorFacts).allSatisfy(x->assertThat(x.get("source_id")).isEqualTo(previousId));
    var gap=new com.smartrent.analytics.application.UtilityInsightsService.Month(previousId,period.minusMonths(2),before,before,java.math.BigDecimal.ZERO,java.math.BigDecimal.ZERO,java.math.BigDecimal.ZERO,false);
    when(utilities.caseInsights(actor,contract,period)).thenReturn(new com.smartrent.analytics.application.UtilityInsightsService.Insights(contract,50,3,List.of(current,gap)));
    assertThat(service.preview(actor,"invoice",id,"EXPLAIN","So sánh").get("fact_items").toString()).doesNotContain("electricity_comparison", "previous_electricity");
  }

  @Test
  void unapprovedRealModeNeverCallsProvider() {
    doThrow(new ApiFailure(403, "AI_REAL_DATA_NOT_APPROVED", "Blocked")).when(policy).requireProviderAccess();
    assertThatThrownBy(() -> assistant.preview(actor, "contract", id, "SUMMARY", "Tóm tắt"))
        .isInstanceOf(ApiFailure.class);
    verifyNoInteractions(ai, contracts, cases);
  }

  @Test
  void modelSelectsOnlyOriginalCitationsAndServerRendersFinancialFacts() {
    when(ai.advice(eq(actor.id()), anyString(), anyString()))
        .thenReturn(
            new AiProvider.CaseAdvice(
                "REVIEW_CONTRACT",
                List.of(message.toString()),
                List.of("Tiền phòng theo ngày thực tế."),
                false));
    var result = assistant.preview(actor, "contract", id, "EXPLAIN", "Giải thích hợp đồng");
    assertThat(result.get("state")).isEqualTo("AVAILABLE");
    assertThat(result.get("facts").toString()).contains("3100000", "500000");
    assertThat((List<?>) result.get("citations")).hasSize(2);
    assertThat(result.get("source_version").toString()).hasSize(64);
  }

  @Test
  void inventedClauseOrMessageIsRejected() {
    when(ai.advice(eq(actor.id()), anyString(), anyString()))
        .thenReturn(
            new AiProvider.CaseAdvice(
                "ACKNOWLEDGE", List.of(UUID.randomUUID().toString()), List.of(), false));
    var result = assistant.preview(actor, "contract", id, "SUMMARY", "Tóm tắt");
    assertThat(result.get("state")).isEqualTo("INVALID");
    assertThat(result.get("suggestion")).isEqualTo("");
    assertThat((List<?>) result.get("citations")).isEmpty();
    when(ai.advice(eq(actor.id()), anyString(), anyString()))
        .thenReturn(
            new AiProvider.CaseAdvice(
                "REVIEW_CONTRACT", List.of(), List.of("Tiền cọc là bảy triệu đồng"), false));
    assertThat(assistant.preview(actor, "contract", id, "EXPLAIN", "Giá cọc").get("state"))
        .isEqualTo("INVALID");
  }

  @Test
  void quotaAndProviderFailuresPreserveManualFacts() {
    when(ai.advice(eq(actor.id()), anyString(), anyString())).thenThrow(new AiUnavailable());
    var r = assistant.preview(actor, "contract", id, "SUMMARY", "Tóm tắt");
    assertThat(r.get("state")).isEqualTo("UNAVAILABLE");
    assertThat(r.get("facts").toString()).contains("3100000");
    when(ai.advice(eq(actor.id()), anyString(), anyString()))
        .thenThrow(new ApiFailure(429, "RATE_LIMITED", "Quota"));
    assertThat(assistant.preview(actor, "contract", id, "SUMMARY", "Tóm tắt").get("state"))
        .isEqualTo("RATE_LIMITED");
  }
  @Test void groundedNarrativeResolvesOnlyAuthorizedFactsAndClearsEveryOutputOnInvalidReference() {
    when(ai.advice(eq(actor.id()), anyString(), anyString())).thenReturn(new AiProvider.CaseAdvice("REVIEW_CONTRACT",List.of(),List.of(),false,
        "Đối chiếu {{fact:contract.monthly_rent}}.","Xin làm rõ điều khoản trước khi xác nhận.",List.of(),List.of("Đọc văn bản gốc."),List.of("contract.monthly_rent")));
    var result=assistant.preview(actor,"contract",id,"EXPLAIN","Giải thích");
    assertThat(result.get("summary").toString()).contains("3100000");
    assertThat(result.get("suggestion").toString()).contains("Xin làm rõ");
    for (String unsafe : List.of("{{fact:hidden.total}}", "Đã trả 9000000 đồng")) {
      when(ai.advice(eq(actor.id()), anyString(), anyString())).thenReturn(new AiProvider.CaseAdvice("REVIEW_CONTRACT",List.of(),List.of(),false,
          unsafe,"Xin kiểm tra.",List.of(),List.of(),List.of()));
      var invalid=assistant.preview(actor,"contract",id,"EXPLAIN","Giải thích");
      assertThat(invalid).containsEntry("state","INVALID").containsEntry("summary","").containsEntry("suggestion","");
      assertThat((List<?>)invalid.get("fact_items")).isNotEmpty();
    }
  }

  @Test void successorClauseCitationPointsToTheActualContractAndNeverQuotesRedactionMarkers() {
    var nextId=UUID.randomUUID();var next=new Contract();next.id=nextId;
    next.startDate=java.time.LocalDate.parse("2026-12-01");next.endDate=java.time.LocalDate.parse("2027-11-30");
    next.monthlyRent=3300000L;next.depositAmount=600000L;next.terms="Hai bên đối chiếu điều khoản kỳ mới.";
    when(contracts.visible(nextId,actor)).thenReturn(next);
    when(operations.renewal(id)).thenReturn(Map.of("previous_id",id,"successor_id",nextId));
    when(ai.advice(eq(actor.id()),anyString(),anyString())).thenReturn(new AiProvider.CaseAdvice("REVIEW_CONTRACT",List.of(),List.of(next.terms),false));
    var result=assistant.preview(actor,"contract",id,"EXPLAIN","So sánh hợp đồng");
    assertThat(((Map<?,?>)((List<?>)result.get("citations")).get(0)).get("id")).isEqualTo(nextId);
    next.terms="Thông tin [REDACTED]";
    when(ai.advice(eq(actor.id()),anyString(),anyString())).thenReturn(new AiProvider.CaseAdvice("REVIEW_CONTRACT",List.of(),List.of(next.terms),false));
    assertThat(assistant.preview(actor,"contract",id,"EXPLAIN","Trích điều khoản")).containsEntry("state","INVALID");
  }

}
