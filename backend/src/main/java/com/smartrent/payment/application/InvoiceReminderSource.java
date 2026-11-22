package com.smartrent.payment.application;
import com.smartrent.contract.application.ContractAccess;
import com.smartrent.tenant.application.TenantAccess;
import com.smartrent.payment.persistence.InvoiceStore;
import com.smartrent.shared.application.ReminderSource;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
@Profile("!foundation-test")
public class InvoiceReminderSource implements ReminderSource {
  private final InvoiceStore db; private final ContractAccess contracts; private final TenantAccess tenants;
  public InvoiceReminderSource(InvoiceStore db, ContractAccess contracts, TenantAccess tenants) {this.db=db;this.contracts=contracts;this.tenants=tenants;}
  @Transactional(readOnly=true)
  public List<Candidate> candidates(LocalDate today,UUID afterId,int limit) {
    var rows=db.rows("SELECT i.id,i.contract_id,i.due_date FROM invoices i WHERE i.issue_state='ISSUED' AND i.due_date<=:soon AND (CAST(:after AS uuid) IS NULL OR i.id>CAST(:after AS uuid)) AND EXISTS(SELECT 1 FROM invoice_item_balances x WHERE x.invoice_id=i.id AND x.amount>x.paid) ORDER BY i.id LIMIT :limit", "soon",today.plusDays(7),"after",afterId,"limit",Math.max(1,Math.min(limit,100)));
    return rows.stream().map(r->{var due=((java.sql.Date)r.get("due_date")).toLocalDate();var c=contracts.internal((UUID)r.get("contract_id"));String stage=due.isBefore(today)?"OVERDUE":due.equals(today)?"DUE":"SOON";String text=stage.equals("OVERDUE")?"Hóa đơn đã quá hạn thanh toán. Vui lòng kiểm tra công nợ.":stage.equals("DUE")?"Hóa đơn đến hạn thanh toán hôm nay.":"Hóa đơn sẽ đến hạn trong 7 ngày tới.";return new Candidate((UUID)r.get("id"),"invoice","PAYMENT_REMINDER",stage,due,List.of(contracts.owner(c.id),tenants.user(c.tenantProfileId)),text);}).toList();
  }
}
