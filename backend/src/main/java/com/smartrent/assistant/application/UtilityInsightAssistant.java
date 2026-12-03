package com.smartrent.assistant.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartrent.aiintegration.application.*;
import com.smartrent.analytics.application.UtilityInsightsService;
import com.smartrent.identity.application.Actor;
import com.smartrent.shared.api.ApiFailure;
import java.time.LocalDate;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** Authorized snapshot is obtained before the provider call, outside a database transaction. */
@Service @Profile("!foundation-test")
public class UtilityInsightAssistant {
  private final UtilityInsightsService insights;
  private final AiGateway gateway;
  private final ObjectMapper json;
  @org.springframework.beans.factory.annotation.Autowired
  private com.smartrent.payment.application.InvoiceInsightFacts invoiceFacts;
  public UtilityInsightAssistant(UtilityInsightsService insights,AiGateway gateway,ObjectMapper json) {
    this.insights=insights;this.gateway=gateway;this.json=json;
  }
  public AiProvider.UtilityAdvice preview(Actor actor,UUID contract,LocalDate period) {
    if(period==null || period.getDayOfMonth()!=1) throw ApiFailure.invalid();
    var data=insights.tenantInsights(actor,contract,12);
    var selected=data.months().stream().filter(m->m.billingPeriod().equals(period)).findFirst().orElseThrow(ApiFailure::missing);
    var sourcePeriods=new LinkedHashSet<String>();sourcePeriods.add(period.toString());
    if(selected.electricity().baselineDailyAverage()!=null || selected.water().baselineDailyAverage()!=null)
      for(int i=1;i<=3;i++) sourcePeriods.add(period.minusMonths(i).toString());
    try {
      var source = new LinkedHashMap<String,Object>(Map.of("selected_period",period,"evidence_periods",sourcePeriods,
          "electricity",selected.electricity(),"water",selected.water(),"invoice_adjusted",selected.adjusted(),"threshold_percent",50));
      if(invoiceFacts != null) source.put("invoice", invoiceFacts.snapshot(actor, selected.invoiceId()));
      var context = json.writeValueAsString(source);
      var advice=gateway.utilityAdvice(actor.id(),context,sourcePeriods,period.toString());
      boolean incomplete=java.util.stream.Stream.of(selected.electricity(),selected.water())
          .anyMatch(m->!Set.of("NORMAL","HIGH_USAGE","ZERO_BASELINE").contains(m.status()));
      return new AiProvider.UtilityAdvice(advice.summary(),advice.possibleCauses(),advice.checks(),advice.savingTips(),
          advice.evidencePeriods(),advice.requiresMoreInformation()||incomplete);
    } catch(AiUnavailable e) {
      throw new ApiFailure(503,"AI_UNAVAILABLE","AI tạm chưa khả dụng; bạn vẫn có thể xem thống kê và kiểm tra thủ công.");
    } catch(AiInvalid e) {
      throw new ApiFailure(502,"AI_INVALID","AI chưa trả được giải thích hợp lệ.");
    } catch(JsonProcessingException e) { throw new AiInvalid(); }
  }
}
