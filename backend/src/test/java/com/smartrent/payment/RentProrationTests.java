package com.smartrent.payment;
import com.smartrent.payment.application.RentProration;
import com.smartrent.shared.api.ApiFailure;
import java.time.LocalDate;
import org.junit.jupiter.params.ParameterizedTest;import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
class RentProrationTests {
 @ParameterizedTest @CsvSource({"2025-02-01,2025-02-01,2025-02-28,2800,2800,28","2024-02-01,2024-02-01,2024-02-29,2900,2900,29","2026-04-01,2026-04-01,2026-04-30,3000,3000,30","2026-01-01,2026-01-01,2026-01-31,3100,3100,31","2026-01-01,2026-01-15,2026-01-15,3100,100,1","2025-02-01,2025-02-28,2025-03-03,1000,36,1","2026-04-01,2026-04-16,2026-04-30,1001,501,15","2026-01-01,2025-12-20,2026-02-10,3100,3100,31","2026-02-01,2026-01-31,2026-02-01,2800,100,1"})
 void includesBothEndpointsAndRoundsHalfUp(String p,String s,String e,long monthly,long amount,long days){var q=RentProration.quote(monthly,LocalDate.parse(p),LocalDate.parse(s),LocalDate.parse(e));assertThat(q.amount()).isEqualTo(amount);assertThat(q.days()).isEqualTo(days);}
 @Test void refusesNonOverlappingPeriod(){assertThatThrownBy(()->RentProration.quote(1000,LocalDate.parse("2026-03-01"),LocalDate.parse("2026-01-01"),LocalDate.parse("2026-02-28"))).isInstanceOf(ApiFailure.class);}
}
