package com.smartrent.analytics;
import static org.assertj.core.api.Assertions.*;
import com.smartrent.analytics.domain.UtilityInsightPolicy;
import com.smartrent.analytics.domain.UtilityInsightPolicy.*;
import java.math.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class UtilityInsightPolicyTests {
 final LocalDate start=LocalDate.of(2026,1,1),period=LocalDate.of(2026,5,1),end=start.plusYears(1),today=end;
 List<Sample> samples(String daily) {
  var result=new ArrayList<Sample>();BigDecimal previous=BigDecimal.ZERO;
  for(int i=0;i<5;i++) {
   var p=start.plusMonths(i);int days=i==0?0:(int)java.time.temporal.ChronoUnit.DAYS.between(p.minusDays(1),p.plusMonths(1).minusDays(1));
   var next=previous.add(BigDecimal.valueOf(days).multiply(new BigDecimal(i==4?daily:"10")));
   result.add(new Sample(p,p.plusMonths(1).minusDays(1),previous,next,BigDecimal.valueOf(3000)));previous=next;
  }return result;
 }
 Metric evaluate(List<Sample> s,Set<LocalDate> issued,LocalDate first) {
  return UtilityInsightPolicy.evaluate(period,s,issued,first,end,today,BigDecimal.valueOf(900000));
 }
 Set<LocalDate> issued(){return Set.of(start,start.plusMonths(1),start.plusMonths(2),start.plusMonths(3),period);}
 @ParameterizedTest @CsvSource({"14.9999,NORMAL","15,HIGH_USAGE","20,HIGH_USAGE","0,NORMAL"})
 void inclusiveThresholdUsesUnroundedWeightedDailyConsumption(String daily,String status) {
  var metric=evaluate(samples(daily),issued(),start);assertThat(metric.status()).isEqualTo(status);
  assertThat(metric.baselineDailyAverage()).isEqualByComparingTo("10");
  assertThat(metric.measurementDays()).isEqualTo(31L);
 }
 @Test void rateOnlyIncreaseDoesNotFlagUsage(){
  var s=samples("10");var last=s.removeLast();s.add(new Sample(last.period(),last.recordedDate(),last.oldValue(),last.newValue(),BigDecimal.valueOf(6000)));
  var m=evaluate(s,issued(),start);assertThat(m.status()).isEqualTo("NORMAL");assertThat(m.rateChangePercent()).isEqualByComparingTo("100");
 }
 @Test void missingOrVoidPriorInvoicePreventsHistoricalComparison(){
  var issued=new HashSet<>(issued());issued.remove(start.plusMonths(2));
  assertThat(evaluate(samples("20"),issued,start).status()).isEqualTo("INSUFFICIENT_HISTORY");
 }
 @Test void missingReadingDoesNotInventConsumption(){
  var s=samples("20");s.removeLast();var m=evaluate(s,issued(),start);
  assertThat(m.status()).isEqualTo("MISSING_READING");assertThat(m.quantity()).isNull();
 }
 @Test void missingAnchorNeverUsesPreviousTenantOrCalendarMonth(){
  var s=samples("20");s.removeFirst();assertThat(evaluate(s,issued(),start).status()).isEqualTo("INSUFFICIENT_HISTORY");
 }
 @Test void partialCurrentAndPartialBaselineAreExcluded(){
  assertThat(UtilityInsightPolicy.evaluate(period,samples("20"),issued(),start,period.plusDays(10),today,BigDecimal.TEN).status()).isEqualTo("PARTIAL_PERIOD");
  assertThat(evaluate(samples("20"),issued(),start.plusMonths(1).plusDays(3)).status()).isEqualTo("INSUFFICIENT_HISTORY");
 }
 @Test void zeroBaselineDoesNotDivideOrClaimAnAnomaly(){
  var s=samples("0");for(int i=0;i<4;i++){var a=s.get(i);s.set(i,new Sample(a.period(),a.recordedDate(),BigDecimal.ZERO,BigDecimal.ZERO,a.rate()));}
  var last=s.getLast();s.set(4,new Sample(last.period(),last.recordedDate(),BigDecimal.ZERO,BigDecimal.TEN,last.rate()));
  assertThat(evaluate(s,issued(),start).status()).isEqualTo("ZERO_BASELINE");assertThat(evaluate(s,issued(),start).changePercent()).isNull();
 }
 @Test void invalidDatesAndDiscontinuousMeterAreNotCompared(){
  var s=samples("20");var last=s.removeLast();
  s.add(new Sample(last.period(),s.getLast().recordedDate(),last.oldValue(),last.newValue(),last.rate()));
  assertThat(evaluate(s,issued(),start).status()).isEqualTo("INVALID_INTERVAL");
  s.removeLast();s.add(new Sample(last.period(),last.recordedDate(),BigDecimal.ONE,last.newValue(),last.rate()));
  assertThat(evaluate(s,issued(),start).status()).isEqualTo("INVALID_INTERVAL");
 }
 @Test void negativeReadingIsExplicitlyInvalid(){
  var s=samples("20");var a=s.removeLast();s.add(new Sample(a.period(),a.recordedDate(),BigDecimal.TEN,BigDecimal.ONE,a.rate()));
  assertThat(evaluate(s,issued(),start).status()).isEqualTo("INVALID_READING");
 }
}
