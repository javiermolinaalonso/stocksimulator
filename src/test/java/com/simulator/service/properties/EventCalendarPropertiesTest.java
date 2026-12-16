package com.simulator.service.properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.event.EarningsCalendarParameters;
import org.junit.jupiter.api.Test;

class EventCalendarPropertiesTest {

  @Test
  void defaults_come_from_the_domain() {
    assertThat(new EventCalendarProperties(null, null).parameters())
        .isEqualTo(EarningsCalendarParameters.standard());
  }

  @Test
  void overrides() {
    var standard = EarningsCalendarParameters.standard();

    assertThat(new EventCalendarProperties(21, 0.08).parameters())
        .isEqualTo(new EarningsCalendarParameters(21, 0.08, standard.indexProfileIds()));
  }

  @Test
  void overrides_each_value_on_its_own() {
    var standard = EarningsCalendarParameters.standard();

    assertThat(new EventCalendarProperties(21, null).parameters())
        .isEqualTo(new EarningsCalendarParameters(21, 0.05, standard.indexProfileIds()));
    assertThat(new EventCalendarProperties(null, 0.08).parameters())
        .isEqualTo(new EarningsCalendarParameters(63, 0.08, standard.indexProfileIds()));
  }

  @Test
  void invalid_values_fail_at_construction() {
    assertThatThrownBy(() -> new EventCalendarProperties(0, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new EventCalendarProperties(null, 0.0))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
