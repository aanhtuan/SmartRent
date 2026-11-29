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
    access.visible(a, type, id);
    policy.requireProviderAccess();
    Inputs.choice(purpose, "EXPLAIN", "SUMMARY", "DRAFT_REPLY");
    Inputs.text(question, 2000);
    var context = new LinkedHashMap<String, Object>();
    String facts;
    Object version;
    String terms = "";
    if (type.equals("invoice")) {
      var x = invoices.view(id, a);
      var invoice = fields(x, "billing_period", "due_date", "issue_state", "payment_state",
          "total", "paid", "outstanding", "refund_due", "overdue");
      var items = (List<?>) x.getOrDefault("items", List.of());
      invoice.put("items", items.stream().map(item -> fields((Map<?, ?>) item, "category", "quantity",
          "unit_price", "amount", "paid", "outstanding", "refund_due")).toList());
      context.put("invoice", invoice);
      version = x.get("revision");
      facts =
          "Phải thu: "
              + value(x.get("total"))
              + " đồng. Đã thu ròng: "
              + value(x.get("paid"))
              + " đồng. Còn nợ: "
              + value(x.get("outstanding"))
              + " đồng. Cần hoàn: "
              + value(x.get("refund_due"))
              + " đồng. Hạn thanh toán: "
              + x.get("due_date")
              + ". Gửi minh chứng chưa phải xác nhận tiền thực nhận.";
    } else if (type.equals("contract")) {
      var c = contracts.visible(id, a);
      terms = c.terms == null ? "" : c.terms;
      var fields = new LinkedHashMap<String, Object>();
      fields.put("start_date", c.startDate);
      fields.put("end_date", c.endDate);
      fields.put("monthly_rent", c.monthlyRent);
      fields.put("deposit_amount", c.depositAmount);
      fields.put("payment_day", c.paymentDay);
      fields.put("terms", text(c.terms));
      fields.put("operations", fields(operations.renewal(id), "state", "transfer_amount",
          "top_up_amount", "refund_amount", "applied_at"));
      fields.put("checkout", fields(operations.checkout(id), "state", "checkout_date",
          "refund_amount", "deduction_amount"));
      var renewal = operations.renewal(id);
      if (renewal != null) {
        var previous = contracts.visible((UUID) renewal.get("previous_id"), a);
        var next = contracts.visible((UUID) renewal.get("successor_id"), a);
        var changes = new LinkedHashMap<String, Object>();
        changes.put("previous_rent", previous.monthlyRent);
        changes.put("successor_rent", next.monthlyRent);
        changes.put("previous_deposit", previous.depositAmount);
        changes.put("successor_deposit", next.depositAmount);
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
    version = CommandDigest.of(version, thread.get("revision"), context.toString());
    var citations = new ArrayList<Map<String, Object>>();
    String state = "AVAILABLE", suggestion = "";
    try {
      var result =
          ai.advice(
              a.id(), "Mục đích: " + purpose + ". " + question, json.writeValueAsString(context));
      suggestion =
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
        if (!terms.contains(quote)) throw new AiInvalid();
        citations.add(
            Map.of(
                "kind",
                "contract_terms",
                "id",
                id,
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
    out.put("suggestion", suggestion);
    out.put("citations", citations);
    out.put("source_type", type);
    out.put("source_id", id);
    out.put("source_version", version);
    out.put("context_is_partial", true);
    out.put("model", "gemma-4-26b-a4b-it");
    out.put("prompt_version", "case-v2");
    out.put("expires_at", Instant.now().plusSeconds(600));
    return out;
  }
}
