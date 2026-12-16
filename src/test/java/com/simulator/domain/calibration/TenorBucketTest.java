package com.simulator.domain.calibration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TenorBucketTest {

  @ParameterizedTest
  @CsvSource({
    "0, UP_TO_30_DAYS",
    "1, UP_TO_30_DAYS",
    "30, UP_TO_30_DAYS",
    "31, DAYS_31_TO_120",
    "120, DAYS_31_TO_120",
    "121, DAYS_121_TO_365",
    "365, DAYS_121_TO_365",
    "366, OVER_365_DAYS",
    "730, OVER_365_DAYS"
  })
  void classifies_calendar_days_into_buckets(long days, TenorBucket expected) {
    assertThat(TenorBucket.of(days)).isEqualTo(expected);
  }

  @Test
  void rejects_negative_days() {
    assertThatThrownBy(() -> TenorBucket.of(-1)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void labels_in_spanish() {
    assertThat(TenorBucket.values())
        .extracting(TenorBucket::label)
        .containsExactly("≤ 30 días", "31-120 días", "121-365 días", "> 365 días");
  }

  @Test
  void declaration_order_is_the_report_order() {
    assertThat(TenorBucket.values())
        .containsExactly(
            TenorBucket.UP_TO_30_DAYS,
            TenorBucket.DAYS_31_TO_120,
            TenorBucket.DAYS_121_TO_365,
            TenorBucket.OVER_365_DAYS);
  }
}
