package com.smartrent.payment.application;

import com.smartrent.contract.application.ContractAccess;
import com.smartrent.identity.application.Actor;
import com.smartrent.payment.persistence.InvoiceStore;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public, authorized billing snapshots. No descriptions, receipts or transaction references. */
@Service @Profile("!foundation-test")
public class InvoiceUtilityQueries {
  public record Bill(UUID invoiceId, LocalDate billingPeriod, BigDecimal electricityAmount,
      BigDecimal waterAmount, BigDecimal rentAmount, BigDecimal fixedFeesAmount,
      BigDecimal totalAmount, boolean adjusted) {}
  private final InvoiceStore db;
  private final ContractAccess contracts;
  public InvoiceUtilityQueries(InvoiceStore db, ContractAccess contracts) {
    this.db=db; this.contracts=contracts;
  }
  @Transactional(readOnly=true)
  public List<Bill> recent(Actor actor, UUID contract, LocalDate through) {
    contracts.visible(contract,actor);
    return db.rows("SELECT i.id,i.billing_period,"
        + "COALESCE(sum(x.amount) FILTER(WHERE x.category='ELECTRICITY'),0) AS electricity,"
        + "COALESCE(sum(x.amount) FILTER(WHERE x.category='WATER'),0) AS water,"
        + "COALESCE(sum(x.amount) FILTER(WHERE x.category='RENT'),0) AS rent,"
        + "COALESCE(sum(x.amount) FILTER(WHERE x.category NOT IN ('RENT','ELECTRICITY','WATER')),0) AS fees,"
        + "COALESCE(sum(x.amount),0) AS total,"
        + "EXISTS(SELECT 1 FROM invoice_adjustments a WHERE a.invoice_id=i.id) AS adjusted "
        + "FROM invoices i LEFT JOIN invoice_item_balances x ON x.invoice_id=i.id "
        + "WHERE i.contract_id=:contract AND i.issue_state='ISSUED' AND i.billing_period<=:through "
        + "GROUP BY i.id ORDER BY i.billing_period DESC LIMIT 16", "contract",contract,"through",through==null?LocalDate.of(9999,12,1):through)
      .stream().map(r->new Bill((UUID)r.get("id"),((java.sql.Date)r.get("billing_period")).toLocalDate(),
        money(r,"electricity"),money(r,"water"),money(r,"rent"),money(r,"fees"),money(r,"total"),
        Boolean.TRUE.equals(r.get("adjusted")))).toList();
  }
  private static BigDecimal money(Map<String,Object> row,String field) {
    return new BigDecimal(row.get(field).toString());
  }
}
