package com.simulator.domain.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.option.ScheduledEventMove;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ScheduledEventTest {

  private static final UUID ID = new UUID(0, 1);
  private static final LocalDate DATE = LocalDate.of(2026, 4, 10);

  @Test
  void exposes_its_move() {
    var event = new ScheduledEvent(ID, DATE, ScheduledEventType.EARNINGS, 0.05);

    assertThat(event.move()).isEqualTo(new ScheduledEventMove(DATE, 0.05));
  }

  @Test
  void rejects_null_fields() {
    assertThatThrownBy(() -> new ScheduledEvent(null, DATE, ScheduledEventType.NEWS, 0.05))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("id");
    assertThatThrownBy(() -> new ScheduledEvent(ID, null, ScheduledEventType.NEWS, 0.05))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("date");
    assertThatThrownBy(() -> new ScheduledEvent(ID, DATE, null, 0.05))
        .isInstanceOf(NullPointerException.class)
        .hasMessage("type");
  }

  @ParameterizedTest
  @ValueSource(
      doubles = {
        0.0,
        -0.01,
        1.0000001,
        Double.NaN,
        Double.POSITIVE_INFINITY,
        Double.NEGATIVE_INFINITY
      })
  void rejects_expected_move_outside_the_open_closed_unit_interval(double move) {
    assertThatThrownBy(() -> new ScheduledEvent(ID, DATE, ScheduledEventType.NEWS, move))
        .isInstanceOfSatisfying(
            InvalidScheduledEventException.class,
            e -> {
              assertThat(e.field()).isEqualTo("expectedMove");
              assertThat(e.getMessage()).contains("salto esperado");
            });
  }

  @ParameterizedTest
  @ValueSource(doubles = {1e-9, 1.0})
  void accepts_the_bounds(double move) {
    assertThatCode(() -> new ScheduledEvent(ID, DATE, ScheduledEventType.NEWS, move))
        .doesNotThrowAnyException();
  }
}
