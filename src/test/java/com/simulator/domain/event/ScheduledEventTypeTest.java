package com.simulator.domain.event;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ScheduledEventTypeTest {

  @Test
  void declares_the_four_types_in_order() {
    assertThat(ScheduledEventType.values())
        .containsExactly(
            ScheduledEventType.EARNINGS,
            ScheduledEventType.NEWS,
            ScheduledEventType.MACRO,
            ScheduledEventType.CORPORATE);
  }

  @ParameterizedTest
  @CsvSource({"EARNINGS, resultados", "NEWS, noticia", "MACRO, macro", "CORPORATE, corporativo"})
  void label_in_spanish(ScheduledEventType type, String label) {
    assertThat(type.label()).isEqualTo(label);
  }
}
