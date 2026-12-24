package com.simulator.domain.forecast.walkforward;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.simulator.domain.forecast.ForecastMethod;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WalkForwardPlanTest {

  private static final LocalDate DAY = TestSimulations.START;

  private static WalkForwardPlan plan(LocalDate from, LocalDate to, int horizon) {
    return new WalkForwardPlan(from, to, ForecastMethod.GBM, horizon);
  }

  @Test
  void rejects_a_period_that_ends_before_it_starts() {
    assertThatIllegalArgumentException().isThrownBy(() -> plan(DAY.plusDays(1), DAY, 14));
  }

  @Test
  void accepts_a_single_day_period() {
    WalkForwardPlan plan = plan(DAY, DAY, 14);

    assertThat(plan.from()).isEqualTo(plan.to()).isEqualTo(DAY);
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 61})
  void rejects_a_horizon_outside_1_to_60(int horizon) {
    assertThatIllegalArgumentException().isThrownBy(() -> plan(DAY, DAY, horizon));
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 60})
  void accepts_the_horizon_limits(int horizon) {
    assertThat(plan(DAY, DAY, horizon).horizon()).isEqualTo(horizon);
  }
}
