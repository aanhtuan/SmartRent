package com.smartrent.analytics.domain;

import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Pure calculations: no provider, persistence, authorization or financial mutations. */
public final class UtilityInsightPolicy {
  private UtilityInsightPolicy() {}
  public record Sample(LocalDate period,LocalDate recordedDate,BigDecimal oldValue,BigDecimal newValue,BigDecimal rate) {}
  public record Metric(BigDecimal quantity,BigDecimal unitRate,BigDecimal amount,
      LocalDate measuredFrom,LocalDate measuredThrough,Long measurementDays,BigDecimal dailyAverage,
      BigDecimal baselineDailyAverage,BigDecimal changePercent,BigDecimal rateChangePercent,String status) {}
  private record Interval(Sample sample,Sample previous,long days,BigDecimal quantity,String reason) {}
  private static Interval interval(Sample now,Sample before,LocalDate start,LocalDate end,LocalDate today) {
    if(now==null) return new Interval(null,null,0,null,"MISSING_READING");
    var q=now.newValue().subtract(now.oldValue());
    String reason=null;
    if(q.signum()<0 || now.oldValue().signum()<0 || now.rate().signum()<0) reason="INVALID_READING";
    else if(start.isAfter(now.period()) || end.isBefore(now.period().plusMonths(1).minusDays(1))) reason="PARTIAL_PERIOD";
    else if(before==null || !before.period().plusMonths(1).equals(now.period())) reason="MISSING_INTERVAL";
    else if(now.recordedDate()==null || before.recordedDate()==null || !now.recordedDate().isAfter(before.recordedDate())
        || now.recordedDate().isAfter(today) || before.recordedDate().isBefore(start)
        || now.recordedDate().isAfter(end) || now.oldValue().compareTo(before.newValue())!=0) reason="INVALID_INTERVAL";
    long days=reason==null?ChronoUnit.DAYS.between(before.recordedDate(),now.recordedDate()):0;
    return new Interval(now,before,days,q,reason);
  }
  public static Metric evaluate(LocalDate period,List<Sample> samples,Set<LocalDate> issuedPeriods,
      LocalDate start,LocalDate end,LocalDate today,BigDecimal amount) {
    Map<LocalDate,Sample> by=new HashMap<>();samples.forEach(s->by.put(s.period(),s));
    var now=interval(by.get(period),by.get(period.minusMonths(1)),start,end,today);
    if(now.sample()==null) return new Metric(null,null,amount,null,null,null,null,null,null,null,"MISSING_READING");
    BigDecimal rateChange=null;
    if(now.previous()!=null && now.previous().rate().signum()>0)
      rateChange=percent(now.sample().rate(),now.previous().rate());
    if(now.reason()!=null) return new Metric(now.quantity(),now.sample().rate(),amount,null,now.sample().recordedDate(),
        null,null,null,null,rateChange,now.reason());
    BigDecimal baselineQuantity=BigDecimal.ZERO;long baselineDays=0;
    for(int i=1;i<=3;i++) {
      var p=period.minusMonths(i);
      var b=interval(by.get(p),by.get(p.minusMonths(1)),start,end,today);
      if(!issuedPeriods.contains(p) || b.reason()!=null) return result(now,amount,null,null,rateChange,"INSUFFICIENT_HISTORY");
      baselineQuantity=baselineQuantity.add(b.quantity());baselineDays+=b.days();
    }
    var baseline=baselineQuantity.divide(BigDecimal.valueOf(baselineDays),8,RoundingMode.HALF_UP);
    if(baselineQuantity.signum()==0) return result(now,amount,baseline,null,rateChange,"ZERO_BASELINE");
    // Compare exact cross-products, never rounded percentages, at the inclusive 50% boundary.
    boolean high=now.quantity().multiply(BigDecimal.valueOf(baselineDays)).multiply(BigDecimal.valueOf(2))
        .compareTo(baselineQuantity.multiply(BigDecimal.valueOf(now.days())).multiply(BigDecimal.valueOf(3)))>=0;
    var change=now.quantity().multiply(BigDecimal.valueOf(baselineDays))
        .divide(baselineQuantity.multiply(BigDecimal.valueOf(now.days())),12,RoundingMode.HALF_UP)
        .subtract(BigDecimal.ONE).multiply(BigDecimal.valueOf(100)).setScale(2,RoundingMode.HALF_UP);
    return result(now,amount,baseline,change,rateChange,high?"HIGH_USAGE":"NORMAL");
  }
  private static Metric result(Interval i,BigDecimal amount,BigDecimal baseline,BigDecimal change,BigDecimal rateChange,String status) {
    return new Metric(i.quantity(),i.sample().rate(),amount,i.previous().recordedDate(),i.sample().recordedDate(),i.days(),
        i.quantity().divide(BigDecimal.valueOf(i.days()),8,RoundingMode.HALF_UP),baseline,change,rateChange,status);
  }
  private static BigDecimal percent(BigDecimal value,BigDecimal baseline) {
    return value.subtract(baseline).multiply(BigDecimal.valueOf(100)).divide(baseline,2,RoundingMode.HALF_UP);
  }
}
