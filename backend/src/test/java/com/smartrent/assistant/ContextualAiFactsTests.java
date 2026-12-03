package com.smartrent.assistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.smartrent.assistant.application.GroundedText;
import com.smartrent.aiintegration.application.AiInvalid;
import com.smartrent.identity.application.*;
import com.smartrent.identity.domain.AccountRole;
import com.smartrent.payment.application.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;

class ContextualAiFactsTests {
  @Test void monetaryComparisonsKeepAdjustmentsReceiptsAndMissingCalendarMonthsDistinct() {
    var actor=new Actor(UUID.randomUUID(),AccountRole.TENANT);UUID id=UUID.randomUUID(),contract=UUID.randomUUID();
    var invoices=mock(InvoiceService.class);var history=mock(InvoiceUtilityQueries.class);
    var current=new LinkedHashMap<String,Object>(Map.of("contract_id",contract,"billing_period","2026-11-01",
        "total",900L,"paid",300L,"outstanding",600L,"refund_due",0L,"revision",2));
    current.put("items",List.of(Map.of("category","RENT","amount",1000L),Map.of("category","OTHER","amount",-100L)));
    current.put("adjustments",List.of(Map.of("delta",-100L,"reason","Private bank reference")));
    when(invoices.view(id,actor)).thenReturn(current);
    var old=new InvoiceUtilityQueries.Bill(UUID.randomUUID(),LocalDate.parse("2026-10-01"),BigDecimal.ZERO,BigDecimal.ZERO,
        BigDecimal.valueOf(800),BigDecimal.ZERO,BigDecimal.valueOf(800),false);
    when(history.recent(actor,contract,LocalDate.parse("2026-10-01"))).thenReturn(List.of(old));
    var facts=new InvoiceInsightFacts(invoices,history);
    var snapshot=facts.snapshot(actor,id);
    assertThat(snapshot.get("change_percent")).isEqualTo(new BigDecimal("12.50"));
    assertThat(snapshot.get("change_amount")).isEqualTo(new BigDecimal("100"));
    assertThat(snapshot.get("paid")).isEqualTo(300L);
    assertThat(snapshot.get("adjustment_total")).isEqualTo(new BigDecimal("-100"));
    assertThat(snapshot.toString()).doesNotContain("Private", "reference");
    var zero=new InvoiceUtilityQueries.Bill(old.invoiceId(),old.billingPeriod(),BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO,false);
    when(history.recent(actor,contract,LocalDate.parse("2026-10-01"))).thenReturn(List.of(zero));
    assertThat(facts.snapshot(actor,id)).containsKey("change_amount").doesNotContainKey("change_percent");
    var gap=new InvoiceUtilityQueries.Bill(old.invoiceId(),LocalDate.parse("2026-09-01"),BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ONE,BigDecimal.ZERO,BigDecimal.ONE,false);
    when(history.recent(actor,contract,LocalDate.parse("2026-10-01"))).thenReturn(List.of(gap));
    assertThat(facts.snapshot(actor,id)).containsEntry("comparison_available",false).doesNotContainKey("change_percent");
  }
  @Test void providerCannotInsertUnknownSourcesOrUnverifiedNumbers() {
    var facts=Map.of("invoice.total","Phải thu: 3100000 đồng");
    assertThat(GroundedText.render("Đối chiếu {{fact:invoice.total}}.",facts)).contains("3100000");
    for(String bad:List.of("Đã trả 9999999 đồng", "{{fact:hidden.total}}", "{{fact:invoice.total", "Khoản phí một triệu", "Tôi đồng ý phương án", "Đã thanh toán hết", "Xem https://example.test", "private@example.test"))
      assertThatThrownBy(()->GroundedText.render(bad,facts)).isInstanceOf(AiInvalid.class);
  }
}
