package com.smartrent.payment.application;

import com.smartrent.contract.application.ContractAccess;
import com.smartrent.identity.application.Actor;
import com.smartrent.payment.persistence.InvoiceStore;
import com.smartrent.shared.api.ApiFailure;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!foundation-test")
public class ContractDebtQueries {
  private final InvoiceStore db;
  private final ContractAccess contracts;
  private final InvoiceService invoices;

  public ContractDebtQueries(InvoiceStore d, ContractAccess c, InvoiceService i) {
    db = d;
    contracts = c;
    invoices = i;
  }

  @Transactional(readOnly = true)
  public void ensureClear(Actor a, UUID id, LocalDate finalDate) {
    var contract = contracts.visible(id, a);
    if (db.rows(
                "SELECT id FROM invoices WHERE contract_id=:id AND issue_state='DRAFT' LIMIT 1",
                "id",
                id)
            .size()
        > 0) throw new ApiFailure(422, "DRAFT_INVOICES", "Còn hóa đơn nháp chưa xử lý.");
    var all =
        db.rows("SELECT id FROM invoices WHERE contract_id=:id AND issue_state='ISSUED'", "id", id);
    if (all.stream()
        .map(x -> invoices.view((UUID) x.get("id"), a))
        .anyMatch(
            x ->
                ((Number) x.get("outstanding")).longValue() > 0
                    || ((Number) x.getOrDefault("refund_due", 0L)).longValue() > 0))
      throw new ApiFailure(
          422, "UNSETTLED_DEBT", "Cần thu đủ và hoàn tiền thừa trước khi kết thúc.");
    if (finalDate != null
        && db.rows(
                "SELECT id FROM invoices WHERE contract_id=:id AND billing_period=:p AND"
                    + " issue_state='ISSUED'",
                "id",
                id,
                "p",
                finalDate.withDayOfMonth(1))
            .isEmpty()
        && db.rows(
                "SELECT id FROM payments WHERE contract_id=:id AND billing_period=:p AND"
                    + " status='PAID'",
                "id",
                id,
                "p",
                finalDate.withDayOfMonth(1))
            .isEmpty())
      throw new ApiFailure(
          422, "FINAL_INVOICE_REQUIRED", "Cần phát hành và quyết toán hóa đơn kỳ cuối.");
    if (finalDate != null && contract.monthlyRent != null) {
      var amounts =
          db.rows(
              "SELECT i.billing_period,COALESCE(sum(CASE WHEN x.category='RENT' THEN x.amount ELSE"
                  + " 0 END),0) AS rent FROM invoices i JOIN invoice_item_balances x ON"
                  + " x.invoice_id=i.id WHERE i.contract_id=:id AND i.issue_state='ISSUED' GROUP BY"
                  + " i.billing_period",
              "id",
              id);
      for (var row : amounts) {
        LocalDate period = ((java.sql.Date) row.get("billing_period")).toLocalDate();
        long expected =
            period.isAfter(finalDate)
                ? 0
                : RentProration.quote(contract.monthlyRent, period, contract.startDate, finalDate)
                    .amount();
        if (((Number) row.get("rent")).longValue() != expected)
          throw new ApiFailure(
              422,
              "FINAL_RENT_MISMATCH",
              "Điều chỉnh tiền thuê theo ngày trả đã thống nhất và hoàn tiền thừa trước khi kết"
                  + " thúc.");
      }
    }
    if (!db.rows(
            "SELECT id FROM payments WHERE contract_id=:id AND status<>'PAID' LIMIT 1", "id", id)
        .isEmpty()) throw ApiFailure.state();
  }
}
