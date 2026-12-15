package com.simulator.domain.option;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ScheduledEventMoveTest {

  private static final LocalDate DATE = LocalDate.of(2026, 4, 10);

  @Test
  void keeps_date_and_move() {
    var event = new ScheduledEventMove(DATE, 0.05);

    assertThat(event.date()).isEqualTo(DATE);
    assertThat(event.logMoveVolatility()).isEqualTo(0.05);
  }

  @Test
  void zero_move_is_valid() {
    assertThat(new ScheduledEventMove(DATE, 0).logMoveVolatility()).isZero();
  }

  @Test
  void rejects_null_date() {
    assertThatThrownBy(() -> new ScheduledEventMove(null, 0.05))
        .isInstanceOf(NullPointerException.class);
  }

  @ParameterizedTest
  @ValueSource(doubles = {-0.01, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
  void rejects_invalid_move(double move) {
    assertThatThrownBy(() -> new ScheduledEventMove(DATE, move))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
