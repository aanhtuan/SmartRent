package com.smartrent.analytics.application;

import com.smartrent.analytics.domain.UtilityInsightPolicy;
import com.smartrent.analytics.domain.UtilityInsightPolicy.*;
import com.smartrent.contract.application.*;
import com.smartrent.identity.application.Actor;
import com.smartrent.notification.application.UtilityAlertNotifications;
import com.smartrent.payment.application.InvoiceUtilityQueries;
import com.smartrent.shared.api.ApiFailure;
import com.smartrent.shared.application.InvoiceIssued;
import com.smartrent.tenant.application.TenantAccess;
import com.smartrent.utility.application.UtilityHistoryQueries;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service @Profile("!foundation-test")
public class UtilityInsightsService {
  public record Month(UUID invoiceId,LocalDate billingPeriod,Metric electricity,Metric water,
      BigDecimal rentAmount,BigDecimal fixedFeesAmount,BigDecimal totalAmount,boolean adjusted) {
    public boolean highUsage() { return "HIGH_USAGE".equals(electricity.status()) || "HIGH_USAGE".equals(water.status()); }
  }
  public record Insights(UUID contractId,int thresholdPercent,int baselinePeriods,List<Month> months) {}
  private final ContractAccess contracts;
  private final ContractOperationQueries operations;
  private final InvoiceUtilityQueries invoices;
  private final UtilityHistoryQueries readings;
  private final TenantAccess tenants;
  private final UtilityAlertNotifications alerts;
  private final Clock clock;
  public UtilityInsightsService(ContractAccess contracts,ContractOperationQueries operations,
      InvoiceUtilityQueries invoices,UtilityHistoryQueries readings,TenantAccess tenants,
      UtilityAlertNotifications alerts,Clock clock) {
    this.contracts=contracts;this.operations=operations;this.invoices=invoices;this.readings=readings;
    this.tenants=tenants;this.alerts=alerts;this.clock=clock;
  }
  @Transactional(readOnly=true)
  public Insights tenantInsights(Actor actor,UUID contract,int months) {
    if(actor.landlord()) throw new ApiFailure(403,"FORBIDDEN","Chỉ người thuê xem thống kê cá nhân.");
    return load(actor,contract,months,null);
  }
  @Transactional(readOnly=true)
  public Insights caseInsights(Actor actor, UUID contract, LocalDate period) {
    return load(actor, contract, 2, period);
  }
  private Insights load(Actor actor,UUID contract,int months,LocalDate through) {
    if(months<1 || months>12) throw ApiFailure.invalid();
    var c=contracts.visible(contract,actor);
    var bills=invoices.recent(actor,contract,through);
    if(bills.isEmpty()) return new Insights(contract,50,3,List.of());
    var last=bills.getFirst().billingPeriod();
    var history=readings.between(actor,contract,last.minusMonths(16),last);
    var electricity=history.stream().map(r->new Sample(r.billingPeriod(),r.recordedDate(),r.oldElectricity(),r.newElectricity(),r.electricityRate())).toList();
    var water=history.stream().map(r->new Sample(r.billingPeriod(),r.recordedDate(),r.oldWater(),r.newWater(),r.waterRate())).toList();
    var issued=new HashSet<LocalDate>();bills.forEach(b->issued.add(b.billingPeriod()));
    var end=operations.billingEnd(c);
    var today=LocalDate.now(clock.withZone(ZoneId.of("Asia/Ho_Chi_Minh")));
    var result=bills.stream().filter(b->!b.billingPeriod().isBefore(last.minusMonths(months-1)))
      .map(b->new Month(b.invoiceId(),b.billingPeriod(),
        UtilityInsightPolicy.evaluate(b.billingPeriod(),electricity,issued,c.startDate,end,today,b.electricityAmount()),
        UtilityInsightPolicy.evaluate(b.billingPeriod(),water,issued,c.startDate,end,today,b.waterAmount()),
        b.rentAmount(),b.fixedFeesAmount(),b.totalAmount(),b.adjusted())).toList();
    return new Insights(contract,50,3,result);
  }
  /** Synchronous listener joins the issuing transaction; provider is never called here. */
  @EventListener
  @Transactional(propagation=org.springframework.transaction.annotation.Propagation.MANDATORY)
  public void issued(InvoiceIssued event) {
    var data=load(event.actor(),event.contractId(),1,event.billingPeriod());
    data.months().stream().filter(m->m.invoiceId().equals(event.invoiceId()) && m.highUsage()).findFirst()
      .ifPresent(m->alerts.once(tenants.user(contracts.visible(event.contractId(),event.actor()).tenantProfileId),m.invoiceId()));
  }
}
