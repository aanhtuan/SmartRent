package com.smartrent.payment.application;

import com.smartrent.identity.application.Actor;
import java.math.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** Read-only financial snapshot shared by case analysis and utility explanations. */
@Service @Profile("!foundation-test")
public class InvoiceInsightFacts {
  private final InvoiceService invoices;
  private final InvoiceUtilityQueries history;
  public InvoiceInsightFacts(InvoiceService invoices, InvoiceUtilityQueries history) {
    this.invoices = invoices; this.history = history;
  }
  public Map<String,Object> snapshot(Actor actor, UUID id) {
    var current = invoices.view(id, actor);
    var result = new LinkedHashMap<String,Object>();
    for (String key : List.of("billing_period", "due_date", "issue_state", "payment_state", "total", "paid", "outstanding", "refund_due", "revision"))
      result.put(key, current.get(key));
    var categories = new LinkedHashMap<String,BigDecimal>();
    var items = (List<?>) current.getOrDefault("items", List.of());
    result.put("items", items.stream().map(x -> {
      var row = (Map<?,?>) x; var safe = new LinkedHashMap<String,Object>();
      for (String key : List.of("category", "quantity", "unit_rate", "amount", "paid", "outstanding", "refund_due")) safe.put(key, row.get(key));
      categories.merge((String) row.get("category"), decimal(row.get("amount")), BigDecimal::add);
      return safe;
    }).toList());
    result.put("category_amounts", categories);
    var adjustments = (List<?>) current.getOrDefault("adjustments", List.of());
    result.put("adjustment_total", adjustments.stream().map(x -> decimal(((Map<?,?>) x).get("delta"))).reduce(BigDecimal.ZERO, BigDecimal::add));
    var period = LocalDate.parse(current.get("billing_period").toString());
    UUID contract = (UUID)current.get("contract_id");
    var previous = history.recent(actor, contract, period.minusMonths(1)).stream()
        .filter(x -> x.billingPeriod().equals(period.minusMonths(1))).findFirst();
    result.put("previous_period", period.minusMonths(1));
    result.put("comparison_available", previous.isPresent());
    previous.ifPresent(b -> {
      result.put("previous_invoice_id", b.invoiceId());
      result.put("previous_total", b.totalAmount());
      result.put("change_amount", decimal(current.get("total")).subtract(b.totalAmount()));
      if (b.totalAmount().signum()>0) result.put("change_percent", decimal(current.get("total")).subtract(b.totalAmount())
          .multiply(BigDecimal.valueOf(100)).divide(b.totalAmount(), 2, RoundingMode.HALF_UP));
      result.put("previous_categories", Map.of("RENT", b.rentAmount(), "ELECTRICITY", b.electricityAmount(),
          "WATER", b.waterAmount(), "OTHER_FEES", b.fixedFeesAmount()));
    });
    return result;
  }
  private static BigDecimal decimal(Object x) { return x == null ? BigDecimal.ZERO : new BigDecimal(x.toString()); }
}
