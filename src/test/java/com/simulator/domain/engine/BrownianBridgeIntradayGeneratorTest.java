package com.simulator.domain.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.model.Candle;
import com.simulator.support.FixedRandom;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class BrownianBridgeIntradayGeneratorTest {

  private static final LocalDate DATE = LocalDate.of(2026, 1, 5);
  private static final double OPEN = 100.0;
  private static final double CLOSE = 104.0;
  private static final double LOG_VOLATILITY = 0.015;
  private static final long VOLUME = 500_000L;

  @Test
  void defaults_to_eight_steps() {
    assertThat(new BrownianBridgeIntradayGenerator().steps()).isEqualTo(8);
  }

  @Test
  void rejects_fewer_than_two_steps() {
    assertThatThrownBy(() -> new BrownianBridgeIntradayGenerator(1))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("steps");
  }

  @Test
  void keeps_open_and_close_as_extremes_without_noise() {
    Candle candle = generate(new FixedRandom(0.0));

    assertThat(candle.open()).isEqualTo(OPEN);
    assertThat(candle.close()).isEqualTo(CLOSE);
    assertThat(candle.high()).isEqualTo(CLOSE);
    assertThat(candle.low()).isEqualTo(OPEN);
    assertThat(candle.volume()).isEqualTo(VOLUME);
    assertThat(candle.date()).isEqualTo(DATE);
  }

  @Test
  void raises_the_high_with_positive_noise() {
    Candle candle = generate(new FixedRandom(3.0));

    assertThat(candle.high()).isGreaterThan(Math.max(OPEN, CLOSE));
    assertThat(candle.low()).isEqualTo(Math.min(OPEN, CLOSE));
  }

  @Test
  void lowers_the_low_with_negative_noise() {
    Candle candle = generate(new FixedRandom(-3.0));

    assertThat(candle.low()).isLessThan(Math.min(OPEN, CLOSE));
    assertThat(candle.high()).isEqualTo(Math.max(OPEN, CLOSE));
  }

  @Test
  void keeps_ohlc_invariants_with_extreme_noise() {
    Candle candle = generate(new FixedRandom(25.0));

    assertThat(candle.low()).isLessThanOrEqualTo(Math.min(candle.open(), candle.close()));
    assertThat(candle.high()).isGreaterThanOrEqualTo(Math.max(candle.open(), candle.close()));
  }

  private static Candle generate(RandomProvider random) {
    return new BrownianBridgeIntradayGenerator()
        .generate(DATE, OPEN, CLOSE, LOG_VOLATILITY, VOLUME, random);
  }
}
