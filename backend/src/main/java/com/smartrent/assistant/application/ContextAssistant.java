package com.smartrent.assistant.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartrent.aiintegration.application.*;
import com.smartrent.contract.application.*;
import com.smartrent.coordination.application.*;
import com.smartrent.identity.application.Actor;
import com.smartrent.maintenance.application.MaintenanceQueries;
import com.smartrent.payment.application.InvoiceService;
import com.smartrent.shared.api.*;
import com.smartrent.shared.application.*;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("!foundation-test")
public class ContextAssistant {
  private final CaseAccess access;
  private final CaseService cases;
  private final ContractAccess contracts;
  private final ContractOperationQueries operations;
  private final MaintenanceQueries maintenance;
  private final InvoiceService invoices;
  private final AiGateway ai;
  private final SyntheticRuntimePolicy policy;
  private final ObjectMapper json;
  private com.smartrent.payment.application.InvoiceInsightFacts invoiceFacts;
  private com.smartrent.analytics.application.UtilityInsightsService utilityFacts;

  @org.springframework.beans.factory.annotation.Autowired
  public ContextAssistant(CaseAccess a, CaseService cs, ContractAccess c, ContractOperationQueries o,
      MaintenanceQueries m, InvoiceService i, AiGateway ai, SyntheticRuntimePolicy p, ObjectMapper j,
      com.smartrent.payment.application.InvoiceInsightFacts billing,
      com.smartrent.analytics.application.UtilityInsightsService utilities) {
    this(a, cs, c, o, m, i, ai, p, j);
    invoiceFacts = billing; utilityFacts = utilities;
  }

  public ContextAssistant(
      CaseAccess a,
      CaseService cs,
      ContractAccess c,
      ContractOperationQueries o,
      MaintenanceQueries m,
      InvoiceService i,
      AiGateway ai,
      SyntheticRuntimePolicy p,
      ObjectMapper j) {
    access = a;
    cases = cs;
    contracts = c;
    operations = o;
    maintenance = m;
    invoices = i;
    this.ai = ai;
    policy = p;
    json = j;
  }

  private static String value(Object value) {
    return value == null ? "chưa có dữ liệu" : value.toString();
  }

  private static Map<String, Object> fields(Map<?, ?> source, String... names) {
    var result = new LinkedHashMap<String, Object>();
    if (source != null)
      for (String name : names) if (source.containsKey(name)) result.put(name, source.get(name));
    return result;
  }

  private String text(String value) {
    return value == null ? "" : ai.minimized(value);
  }

  public Map<String, Object> preview(
      Actor a, String type, UUID id, String purpose, String question) {
    return analyze(a, type, id, purpose, question, true);
  }

  public Map<String, Object> sourceVersion(Actor actor, String type, UUID id) {
    return analyze(actor, type, id, "SUMMARY", "Đối chiếu phiên bản hồ sơ", false);
  }

  private Map<String,Object> analyze(Actor a, String type, UUID id, String purpose, String question, boolean generate) {
    access.visible(a, type, id);
    policy.requireProviderAccess();
    Inputs.choice(purpose, "EXPLAIN", "SUMMARY", "DRAFT_REPLY");
    Inputs.text(question, 2000);
    var context = new LinkedHashMap<String, Object>();
    String facts;
    Object version;
    String terms = "";
    var termSources = new LinkedHashMap<UUID,String>();
    UUID previousInvoiceId = null;
    if (type.equals("invoice")) {
      var x = invoices.view(id, a);
      var invoice = fields(x, "billing_period", "due_date", "issue_state", "payment_state",
          "total", "paid", "outstanding", "refund_due", "overdue");
      var items = (List<?>) x.getOrDefault("items", List.of());
      invoice.put("items", items.stream().map(item -> fields((Map<?, ?>) item, "category", "quantity",
          "unit_rate", "amount", "paid", "outstanding", "refund_due")).toList());
      var billing = invoiceFacts == null ? invoice : invoiceFacts.snapshot(a, id);
      previousInvoiceId = (UUID)billing.get("previous_invoice_id");
      var providerBill = new LinkedHashMap<>(billing);
      providerBill.remove("previous_invoice_id");
      context.put("invoice", providerBill);
      if (utilityFacts != null) {
        var data = utilityFacts.caseInsights(a, (UUID)x.get("contract_id"), java.time.LocalDate.parse(x.get("billing_period").toString()));
        data.months().stream().filter(month -> month.invoiceId().equals(id)).findFirst().ifPresent(month -> {
          context.put("electricity", json.convertValue(month.electricity(), Map.class));
          context.put("water", json.convertValue(month.water(), Map.class));
          data.months().stream().filter(previous -> previous.billingPeriod().equals(month.billingPeriod().minusMonths(1))).findFirst().ifPresent(previous -> {
            context.put("previous_electricity", json.convertValue(previous.electricity(), Map.class));
            context.put("previous_water", json.convertValue(previous.water(), Map.class));
            context.put("electricity_comparison", utilityChange(month.electricity(), previous.electricity()));
            context.put("water_comparison", utilityChange(month.water(), previous.water()));
          });
        });
      }
      version = billing.get("revision");
      facts =
          "Phải thu: "
              + value(billing.get("total"))
              + " đồng. Đã thu ròng: "
              + value(billing.get("paid"))
              + " đồng. Còn nợ: "
              + value(billing.get("outstanding"))
              + " đồng. Cần hoàn: "
              + value(billing.get("refund_due"))
              + " đồng. Hạn thanh toán: "
              + billing.get("due_date")
              + ". Gửi minh chứng chưa phải xác nhận tiền thực nhận.";
    } else if (type.equals("contract")) {
      var c = contracts.visible(id, a);
      terms = text(c.terms);
      termSources.put(id, terms);
      var fields = new LinkedHashMap<String, Object>();
      fields.put("start_date", c.startDate);
      fields.put("end_date", c.endDate);
      fields.put("monthly_rent", c.monthlyRent);
      fields.put("deposit_amount", c.depositAmount);
      fields.put("payment_day", c.paymentDay);
      fields.put("terms", text(c.terms));
      fields.put("operations", fields(operations.renewal(id), "state", "transfer_amount",
          "transferred_amount", "top_up_amount", "refund_amount", "tenant_confirmed_at", "applied_at"));
      fields.put("checkout", fields(operations.checkout(id), "state", "checkout_date",
          "refund_amount", "deduction_amount"));
      fields.put("status", c.status);
      var renewal = operations.renewal(id);
      if (renewal != null) {
        var previous = contracts.visible((UUID) renewal.get("previous_id"), a);
        var next = contracts.visible((UUID) renewal.get("successor_id"), a);
        var changes = new LinkedHashMap<String, Object>();
        termSources.put(previous.id, text(previous.terms));
        termSources.put(next.id, text(next.terms));
        changes.put("previous_start", previous.startDate);
        changes.put("previous_end", previous.endDate);
        changes.put("successor_end", next.endDate);
        changes.put("previous_rent", previous.monthlyRent);
        changes.put("successor_rent", next.monthlyRent);
        changes.put("previous_deposit", previous.depositAmount);
        changes.put("successor_deposit", next.depositAmount);
        if (previous.monthlyRent != null && next.monthlyRent != null)
          changes.put("rent_change", next.monthlyRent - previous.monthlyRent);
        if (previous.depositAmount != null && next.depositAmount != null)
          changes.put("deposit_change", next.depositAmount - previous.depositAmount);
        if (previous.startDate != null && previous.endDate != null && next.startDate != null && next.endDate != null) {
          long oldDays = java.time.temporal.ChronoUnit.DAYS.between(previous.startDate, previous.endDate) + 1;
          long nextDays = java.time.temporal.ChronoUnit.DAYS.between(next.startDate, next.endDate) + 1;
          changes.put("previous_duration_days", oldDays);
          changes.put("successor_duration_days", nextDays);
          changes.put("duration_change_days", nextDays - oldDays);
        }
        changes.put("previous_terms", text(previous.terms));
        changes.put("successor_terms", text(next.terms));
        changes.put("terms_changed", !Objects.equals(previous.terms, next.terms));
        changes.put("successor_starts", next.startDate);
        fields.put("renewal_comparison", changes);
      }
      context.put("contract", fields);
      version = c.updatedAt;
      facts =
          "Thời hạn: "
              + c.startDate
              + " đến "
              + c.endDate
              + ". Giá thuê: "
              + value(c.monthlyRent)
              + " đồng/tháng. Cọc thỏa thuận: "
              + value(c.depositAmount)
              + " đồng. Ngày thanh toán: "
              + value(c.paymentDay)
              + ". Trạng thái: "
              + c.status
              + ".";
    } else {
      var m = maintenance.visible(id, a);
      context.put("description", text(m.originalDescription));
      context.put("status", m.status);
      context.put("outcome", text(m.completionNote));
      context.put("history", maintenance.historySnapshot(a, id));
      context.put("next_actor", "AWAITING_CONFIRMATION".equals(m.status) ? "TENANT"
          : Set.of("PENDING", "PROCESSING").contains(m.status) ? "LANDLORD" : "NONE");
      version = m.workflowRevision;
      facts =
          "Trạng thái yêu cầu: "
              + m.status
              + ". Chủ trọ báo xử lý xong cần chờ người thuê xác nhận.";
    }
    if (type.equals("contract")) {
      var renewal = operations.renewal(id);
      if (renewal != null) {
        var previous = contracts.visible((UUID) renewal.get("previous_id"), a);
        var next = contracts.visible((UUID) renewal.get("successor_id"), a);
        facts +=
            " Hợp đồng kế tiếp: "
                + next.startDate
                + " đến "
                + next.endDate
                + ". Giá thuê cũ / mới: "
                + value(previous.monthlyRent)
                + " / "
                + value(next.monthlyRent)
                + " đồng. Cọc cũ / mới: "
                + value(previous.depositAmount)
                + " / "
                + value(next.depositAmount)
                + " đồng. Điều khoản "
                + (Objects.equals(previous.terms, next.terms)
                    ? "không thay đổi."
                    : "đã thay đổi; cần đọc văn bản gốc của cả hai hợp đồng.");
      }
    }
    var thread = cases.view(a, type, id, 1, 50);
    var messages = ((List<?>) thread.get("messages")).stream()
        .map(message -> (Map<?, ?>) message).toList();
    context.put(
        "conversation",
        messages.stream().map(m -> Map.of("id", m.get("id"), "body", text((String) m.get("body")))).toList());
    var factItems = new ArrayList<Map<String,Object>>();
    collectFacts("", context, factItems, type, id);
    if (previousInvoiceId != null) for (int factIndex=0; factIndex<factItems.size(); factIndex++) {
      var fact = factItems.get(factIndex);
      if (((String)fact.get("id")).startsWith("invoice.previous_") || ((String)fact.get("id")).startsWith("previous_electricity.") || ((String)fact.get("id")).startsWith("previous_water.")) {
        var source = new LinkedHashMap<String,Object>(fact);
        source.put("source_id", previousInvoiceId); source.put("url", "/cases/invoice/"+previousInvoiceId);
        factItems.set(factIndex, source);
      }
    }
    var factValues = new LinkedHashMap<String,String>();
    factItems.forEach(f -> factValues.put((String)f.get("id"), f.get("label") + ": " + f.get("value")));
    context.put("fact_items", factItems.stream().map(f -> Map.of("id", f.get("id"), "label", f.get("label"), "value", f.get("value"))).toList());
    context.put("source_type", type);
    context.put("viewer_role", a.landlord()?"LANDLORD":"TENANT");
    version = CommandDigest.of(version, thread.get("revision"), context.toString());
    if (!generate) return Map.of("source_version", version);
    var citations = new ArrayList<Map<String, Object>>();
    String state = "AVAILABLE", suggestion = "", summary = "";
    List<String> missing = List.of(), nextSteps = List.of();
    boolean requiresMore = false;
    try {
      var result =
          ai.advice(
              a.id(), "Mục đích: " + purpose + ". " + question, json.writeValueAsString(context));
      String fallbackDraft =
          switch (result.intent()) {
            case "REVIEW_CONTRACT" ->
                "Tôi sẽ kiểm tra điều khoản gốc và phản hồi phần cần làm rõ trước khi xác nhận.";
            case "REVIEW_INVOICE" ->
                "Tôi sẽ đối chiếu từng khoản trong hóa đơn và chứng từ. Xin phản hồi các khoản cần"
                    + " làm rõ tại hồ sơ này.";
            case "REVIEW_MAINTENANCE" ->
                "Xin bổ sung tình trạng hiện tại và kết quả kiểm tra tại chỗ để hai bên thống nhất"
                    + " bước xử lý tiếp theo.";
            case "ARRANGE_APPOINTMENT" ->
                "Xin đề xuất khung giờ phù hợp qua mục lịch hẹn. Lịch chỉ được chốt sau khi hai bên"
                    + " đồng ý.";
            case "ACKNOWLEDGE" ->
                "Tôi đã xem thông tin. Tôi sẽ kiểm tra hồ sơ gốc trước khi phản hồi xác nhận.";
            default ->
                "Xin bổ sung nội dung và phần cần kiểm tra để hai bên có đủ thông tin xử lý.";
          };
      if (!factValues.keySet().containsAll(result.factIds())) throw new AiInvalid();
      summary = GroundedText.render(result.summary(), factValues);
      if (summary.isBlank()) summary = facts;
      suggestion = result.draftReply().isBlank() ? fallbackDraft : GroundedText.render(result.draftReply(), factValues);
      missing = result.missingInformation().stream().map(v -> GroundedText.render(v, factValues)).toList();
      nextSteps = result.nextSteps().stream().map(v -> GroundedText.render(v, factValues)).toList();
      requiresMore = result.requiresMoreInformation();
      if (context.get("invoice") instanceof Map<?,?> bill && Boolean.FALSE.equals(bill.get("comparison_available"))) {
        requiresMore = true;
        var gaps = new ArrayList<>(missing);
        if(gaps.size()<5) gaps.add("Chưa có hóa đơn đã phát hành của đúng tháng liền trước để so sánh.");
        missing = List.copyOf(gaps);
      }
      for (String factId : new LinkedHashSet<>(result.factIds())) {
        var source = factItems.stream().filter(f -> f.get("id").equals(factId)).findFirst().orElseThrow(AiInvalid::new);
        citations.add(Map.of("kind", "record", "id", source.get("source_id"), "source_type", type, "quote", factValues.get(factId),
            "url", source.get("url"), "verified_financial_fact", true));
      }
      for (String messageId : new LinkedHashSet<>(result.messageIds())) {
        var m =
            messages.stream()
                .filter(x -> messageId.equals(x.get("id").toString()))
                .findFirst()
                .orElseThrow(AiInvalid::new);
        citations.add(
            Map.of(
                "kind",
                "conversation",
                "id",
                messageId,
                "quote",
                m.get("body"),
                "verified_financial_fact",
                false));
      }
      for (String quote : new LinkedHashSet<>(result.contractQuotes())) {
        if (quote.contains("[REDACTED]")) throw new AiInvalid();
        var source = termSources.entrySet().stream().filter(e -> e.getValue().contains(quote)).findFirst().orElseThrow(AiInvalid::new);
        citations.add(
            Map.of(
                "kind",
                "contract_terms",
                "id",
                source.getKey(),
                "quote",
                quote,
                "verified_financial_fact",
                false));
      }
    } catch (AiUnavailable e) {
      state = "UNAVAILABLE";
    } catch (AiInvalid e) {
      state = "INVALID";
      suggestion = "";
      summary = ""; missing = List.of(); nextSteps = List.of();
      citations.clear();
    } catch (ApiFailure e) {
      if (e.status() != 429) throw e;
      state = "RATE_LIMITED";
    } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
      throw new IllegalStateException("Cannot build authorized context.");
    }
    var out = new LinkedHashMap<String, Object>();
    out.put("state", state);
    out.put("facts", facts);
    out.put("summary", summary);
    out.put("missing_information", missing);
    out.put("next_steps", nextSteps);
    out.put("requires_more_information", requiresMore);
    out.put("fact_items", factItems);
    out.put("suggestion", suggestion);
    out.put("citations", citations);
    out.put("source_type", type);
    out.put("source_id", id);
    out.put("source_version", version);
    out.put("context_is_partial", true);
    out.put("model", "gemma-4-26b-a4b-it");
    out.put("prompt_version", "contextual-v3");
    out.put("expires_at", Instant.now().plusSeconds(600));
    return out;
  }
  private static Map<String,Object> utilityChange(com.smartrent.analytics.domain.UtilityInsightPolicy.Metric current,
      com.smartrent.analytics.domain.UtilityInsightPolicy.Metric previous) {
    var result = new LinkedHashMap<String,Object>();
    if(current.quantity()!=null && previous.quantity()!=null) result.put("quantity_change",current.quantity().subtract(previous.quantity()));
    if(current.unitRate()!=null && previous.unitRate()!=null) result.put("unit_rate_change",current.unitRate().subtract(previous.unitRate()));
    if(current.measurementDays()!=null && previous.measurementDays()!=null) result.put("measurement_days_change",current.measurementDays()-previous.measurementDays());
    return result;
  }
  private static final Map<String,String> LABELS = Map.ofEntries(
      Map.entry("invoice","Hóa đơn"), Map.entry("contract","Hợp đồng"), Map.entry("electricity","Điện"), Map.entry("water","Nước"),
      Map.entry("total","Phải thu"), Map.entry("paid","Đã thu ròng"), Map.entry("outstanding","Còn nợ"), Map.entry("refund_due","Cần hoàn"),
      Map.entry("billing_period","Kỳ hóa đơn"), Map.entry("due_date","Hạn thanh toán"), Map.entry("change_amount","Chênh lệch so với tháng trước"),
      Map.entry("change_percent","Thay đổi (%)"), Map.entry("previous_total","Tổng tháng trước"), Map.entry("previous_period","Tháng trước"),
      Map.entry("comparison_available","Có hóa đơn tháng trước"), Map.entry("category_amounts","Chi phí từng nhóm"), Map.entry("previous_categories","Nhóm phí tháng trước"),
      Map.entry("RENT","Tiền phòng"), Map.entry("ELECTRICITY","Tiền điện"), Map.entry("WATER","Tiền nước"), Map.entry("OTHER_FEES","Phí khác"),
      Map.entry("GARBAGE","Phí vệ sinh"), Map.entry("INTERNET","Internet"), Map.entry("PARKING","Giữ xe"), Map.entry("OTHER","Phí khác"), Map.entry("ADJUSTMENT","Điều chỉnh"),
      Map.entry("adjustment_total","Tổng điều chỉnh"), Map.entry("status","Trạng thái"), Map.entry("next_actor","Bên cần phản hồi"),
      Map.entry("monthly_rent","Tiền phòng mỗi tháng"), Map.entry("deposit_amount","Cọc thỏa thuận"), Map.entry("payment_day","Ngày thanh toán"),
      Map.entry("start_date","Ngày bắt đầu"), Map.entry("end_date","Ngày kết thúc"), Map.entry("quantity","Lượng dùng"), Map.entry("unit_rate","Đơn giá"),
      Map.entry("measurement_days","Số ngày đo"), Map.entry("daily_average","Mức dùng mỗi ngày"), Map.entry("baseline_daily_average","Mức dùng nền mỗi ngày"),
      Map.entry("previous_electricity","Điện tháng liền trước"), Map.entry("previous_water","Nước tháng liền trước"),
      Map.entry("electricity_comparison","Thay đổi điện theo tháng"), Map.entry("water_comparison","Thay đổi nước theo tháng"),
      Map.entry("quantity_change","Chênh lệch lượng dùng"), Map.entry("unit_rate_change","Chênh lệch đơn giá"), Map.entry("measurement_days_change","Chênh lệch số ngày đo"),
      Map.entry("measured_from","Đo từ"), Map.entry("measured_through","Đo đến"), Map.entry("rate_change_percent","Thay đổi đơn giá (%)"),
      Map.entry("previous_rent","Tiền phòng cũ"), Map.entry("successor_rent","Tiền phòng mới"), Map.entry("previous_deposit","Cọc cũ"), Map.entry("successor_deposit","Cọc mới"),
      Map.entry("rent_change","Chênh lệch tiền phòng"), Map.entry("deposit_change","Chênh lệch cọc"),
      Map.entry("previous_duration_days","Thời hạn cũ (ngày, gồm ngày đầu và cuối)"), Map.entry("successor_duration_days","Thời hạn mới (ngày, gồm ngày đầu và cuối)"),
      Map.entry("duration_change_days","Chênh lệch thời hạn (ngày)"),
      Map.entry("terms_changed","Điều khoản có thay đổi"), Map.entry("transfer_amount","Phương án chuyển cọc"), Map.entry("transferred_amount","Cọc đã chuyển"),
      Map.entry("refund_amount","Phương án hoàn cọc"), Map.entry("deduction_amount","Phương án khấu trừ cọc"), Map.entry("top_up_amount","Cọc cần bổ sung"),
      Map.entry("tenant_confirmed_at","Người thuê xác nhận lúc"), Map.entry("applied_at","Đã thực hiện lúc"), Map.entry("checkout_date","Ngày trả phòng"), Map.entry("state","Trạng thái phương án"));
  private static void collectFacts(String prefix, Object value, List<Map<String,Object>> out, String type, UUID id) {
    if (value instanceof Map<?,?> map) {
      for (var e : map.entrySet()) {
        String key = e.getKey().toString();
        if (Set.of("conversation","description","outcome","terms","previous_terms","successor_terms","revision","items","history").contains(key)) continue;
        collectFacts(prefix.isEmpty()?key:prefix+"."+key, e.getValue(), out, type, id);
      }
    } else if (value != null && !(value instanceof Collection<?>)) {
      String label = Arrays.stream(prefix.split("\\.")).map(k -> LABELS.getOrDefault(k,k)).collect(java.util.stream.Collectors.joining(" · "));
      out.add(Map.of("id",prefix,"label",label,"value",value.toString(),"source_type",type,"source_id",id,"url","/cases/"+type+"/"+id));
    }
  }

}
