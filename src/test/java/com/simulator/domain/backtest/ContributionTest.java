package com.simulator.domain.backtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.support.TestSimulations;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ContributionTest {

  @Test
  void accepts_a_positive_amount() {
    Contribution contribution = new Contribution(TestSimulations.START, 500.0);

    assertThat(contribution.date()).isEqualTo(TestSimulations.START);
    assertThat(contribution.amount()).isEqualTo(500.0);
  }

  @Test
  void rejects_a_null_date() {
    assertThatThrownBy(() -> new Contribution(null, 500.0))
        .isInstanceOf(NullPointerException.class);
  }

  @ParameterizedTest
  @ValueSource(
      doubles = {
        0.0,
        -1.0,
        Double.NaN,
        Double.POSITIVE_INFINITY,
        Double.NEGATIVE_INFINITY,
      })
  void rejects_a_non_positive_or_non_finite_amount(double amount) {
    assertThatThrownBy(() -> new Contribution(TestSimulations.START, amount))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
