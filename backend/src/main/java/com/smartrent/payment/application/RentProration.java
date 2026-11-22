package com.smartrent.payment.application;

import com.smartrent.shared.api.ApiFailure;
import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;

public final class RentProration {
  private RentProration() {}

  public record Quote(long amount, long days, int monthDays, LocalDate from, LocalDate through) {}

  public static Quote quote(long monthly, LocalDate period, LocalDate start, LocalDate end) {
    if (monthly < 0
        || period == null
        || period.getDayOfMonth() != 1
        || start == null
        || end == null
        || end.isBefore(start)) throw ApiFailure.invalid();
    LocalDate from = start.isAfter(period) ? start : period,
        last = period.withDayOfMonth(period.lengthOfMonth()),
        through = end.isBefore(last) ? end : last;
    if (through.isBefore(from)) throw ApiFailure.state();
    long days = ChronoUnit.DAYS.between(from, through) + 1;
    long amount =
        BigDecimal.valueOf(monthly)
            .multiply(BigDecimal.valueOf(days))
            .divide(BigDecimal.valueOf(period.lengthOfMonth()), 0, RoundingMode.HALF_UP)
            .longValueExact();
    return new Quote(amount, days, period.lengthOfMonth(), from, through);
  }
}
