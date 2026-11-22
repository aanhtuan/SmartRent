package com.smartrent.payment.application;
import com.smartrent.contract.application.ContractSettlementGuard;
import com.smartrent.contract.domain.Contract;
import com.smartrent.payment.persistence.InvoiceStore;
import com.smartrent.shared.api.ApiFailure;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
@Component
@Profile("!foundation-test")
class PaymentSettlementGuard implements ContractSettlementGuard {
 private final InvoiceStore db;
 PaymentSettlementGuard(InvoiceStore db){this.db=db;}
 public void ensureSettled(Contract c) {
  var rows=db.rows("SELECT i.id FROM invoices i WHERE i.contract_id=:contract AND i.issue_state='ISSUED' AND EXISTS(SELECT 1 FROM invoice_item_balances x WHERE x.invoice_id=i.id AND (x.amount>x.paid OR x.paid>x.amount)) LIMIT 1","contract",c.id);
  if(!rows.isEmpty()||!db.rows("SELECT id FROM payments WHERE contract_id=:contract AND status<>'PAID' LIMIT 1","contract",c.id).isEmpty())throw new ApiFailure(422,"UNSETTLED_DEBT","Settle outstanding invoices before ending the contract.");
 }
}
