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
}
