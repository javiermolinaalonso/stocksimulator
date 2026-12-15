package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class TimeToExpiryTest {

  private static final LocalDate JAN_15 = LocalDate.of(2026, 1, 15);

  @ParameterizedTest
  @CsvSource({
    "2026-01-15, 2026-01-15, 0.0, 0.0",
    "2026-01-15, 2026-01-15, 1.0, 1.0",
    "2026-01-15, 2026-01-15, 0.5, 0.5",
    "2026-01-15, 2026-02-20, 0.0, 36.0",
    "2026-01-15, 2026-02-20, 0.25, 36.25",
    "2026-01-16, 2026-01-19, 0.0, 3.0",
    "2027-12-17, 2028-03-17, 0.0, 91.0",
    "2026-01-15, 2028-01-15, 0.0, 730.0"
  })
  void years_follow_calendar_days_and_session_fraction(
      LocalDate session, LocalDate expiry, double fraction, double numeratorDays) {
    assertThat(TimeToExpiry.years(session, expiry, fraction)).isEqualTo(numeratorDays / 365.0);
  }

  @Test
  void close_and_next_calendar_open_share_time_to_expiry() {
    LocalDate next = JAN_15.plusDays(1);
    assertThat(TimeToExpiry.years(JAN_15, next, 0)).isEqualTo(TimeToExpiry.years(next, next, 1));
  }

  @Test
  void time_to_expiry_decreases_as_the_session_advances() {
    LocalDate expiry = LocalDate.of(2026, 3, 20);
    List<Double> series = new ArrayList<>();
    for (LocalDate d = JAN_15; !d.isAfter(expiry); d = d.plusDays(1)) {
      series.add(TimeToExpiry.years(d, expiry, 0));
    }
    for (int i = 1; i < series.size(); i++) {
      assertThat(series.get(i)).isLessThan(series.get(i - 1));
    }
    assertThat(series.get(series.size() - 1)).isEqualTo(0.0);
  }

  @Test
  void rejects_an_expiry_before_the_session() {
    assertThatThrownBy(() -> TimeToExpiry.years(JAN_15, LocalDate.of(2026, 1, 14), 0))
        .isInstanceOf(InvalidOptionParametersException.class)
        .hasMessageContaining("vencimiento");
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.01, 1.01, Double.NaN})
  void rejects_a_session_fraction_outside_zero_one(double fraction) {
    assertThatThrownBy(() -> TimeToExpiry.years(JAN_15, JAN_15, fraction))
        .isInstanceOf(InvalidOptionParametersException.class)
        .hasMessageContaining("fracción");
  }

  @Test
  void requires_dates() {
    assertThatThrownBy(() -> TimeToExpiry.years(null, JAN_15, 0))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> TimeToExpiry.years(JAN_15, null, 0))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void same_input_same_output() {
    LocalDate expiry = LocalDate.of(2026, 2, 20);
    assertThat(TimeToExpiry.years(JAN_15, expiry, 0.25))
        .isEqualTo(TimeToExpiry.years(JAN_15, expiry, 0.25));
  }
}
