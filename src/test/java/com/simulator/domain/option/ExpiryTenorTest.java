package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ExpiryTenorTest {

  private static final LocalDate SESSION = LocalDate.of(2026, 1, 15);

  @ParameterizedTest
  @CsvSource({
    "2026-01-15, ZERO_DTE",
    "2026-01-16, MONTHLY",
    "2026-07-15, MONTHLY",
    "2026-07-16, QUARTERLY",
    "2028-06-16, QUARTERLY"
  })
  void classifies_by_time_to_expiry(LocalDate expiry, ExpiryTenor expected) {
    assertThat(ExpiryTenor.of(SESSION, expiry)).isEqualTo(expected);
  }

  @ParameterizedTest
  @CsvSource({"2027-02-28, MONTHLY", "2027-03-01, QUARTERLY"})
  void six_months_follow_plus_months_at_month_end(LocalDate expiry, ExpiryTenor expected) {
    assertThat(ExpiryTenor.of(LocalDate.of(2026, 8, 31), expiry)).isEqualTo(expected);
  }

  @Test
  void rejects_expiry_before_session() {
    assertThatThrownBy(() -> ExpiryTenor.of(SESSION, LocalDate.of(2026, 1, 14)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("expiry");
  }

  @Test
  void rejects_null_session() {
    assertThatThrownBy(() -> ExpiryTenor.of(null, SESSION))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("session");
  }

  @Test
  void rejects_null_expiry() {
    assertThatThrownBy(() -> ExpiryTenor.of(SESSION, null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("expiry");
  }
}
