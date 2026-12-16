package com.simulator.domain.calibration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.option.OptionType;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ErrorStatsTest {

  private static final double TOLERANCE = 1e-15;
  private static final double MARKET_VOLATILITY = 0.25;

  private static ContractComparison comparison(double strike, double difference, double vega) {
    PreparedContract contract =
        new PreparedContract(
            OptionType.CALL,
            strike,
            LocalDate.of(2026, 3, 20),
            30,
            30 / 365.0,
            TenorBucket.UP_TO_30_DAYS,
            MoneynessBucket.AT_THE_MONEY,
            MARKET_VOLATILITY,
            vega);
    return new ContractComparison(contract, MARKET_VOLATILITY + difference);
  }

  @Test
  void hand_computed_statistics() {
    ErrorStats stats =
        ErrorStats.of(
            List.of(
                comparison(100, 0.02, 1.0),
                comparison(101, -0.01, 2.0),
                comparison(102, 0.03, 1.0)));

    assertThat(stats.count()).isEqualTo(3);
    assertThat(stats.meanBias()).isCloseTo(0.04 / 3, within(TOLERANCE));
    assertThat(stats.meanAbsoluteError()).isCloseTo(0.02, within(TOLERANCE));
    assertThat(stats.vegaWeightedSquaredError()).isCloseTo(0.000375, within(TOLERANCE));
  }

  @Test
  void empty_statistics_are_zero() {
    assertThat(ErrorStats.EMPTY.count()).isZero();
    assertThat(ErrorStats.EMPTY.meanBias()).isZero();
    assertThat(ErrorStats.EMPTY.meanAbsoluteError()).isZero();
    assertThat(ErrorStats.EMPTY.vegaWeightedSquaredError()).isZero();
    assertThat(ErrorStats.of(List.of())).isEqualTo(ErrorStats.EMPTY);
  }

  @Test
  void zero_total_vega_has_zero_weighted_error() {
    ErrorStats stats =
        ErrorStats.of(List.of(comparison(100, 0.02, 0.0), comparison(101, -0.01, 0.0)));

    assertThat(stats.count()).isEqualTo(2);
    assertThat(stats.meanBias()).isCloseTo(0.005, within(TOLERANCE));
    assertThat(stats.vegaWeightedSquaredError()).isZero();
  }
}
