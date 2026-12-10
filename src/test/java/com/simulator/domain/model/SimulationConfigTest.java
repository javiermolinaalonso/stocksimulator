package com.simulator.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.engine.GeometricBrownianMotionModel;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class SimulationConfigTest {

  private static final LocalDate START = LocalDate.of(2026, 1, 2);

  @Test
  void keeps_valid_configuration() {
    SimulationConfig config = config(0.05, 0.2);

    assertThat(config.ticker()).isEqualTo("ACME");
    assertThat(config.startDate()).isEqualTo(START);
    assertThat(config.days()).isEqualTo(10);
    assertThat(config.paths()).isEqualTo(3);
    assertThat(config.seed()).isEqualTo(7L);
    assertThat(config.initialPrice()).isEqualTo(100.0);
    assertThat(config.model().parameters())
        .containsEntry("annualDrift", "0.05")
        .containsEntry("annualVolatility", "0.2");
  }

  @Test
  void copies_the_configuration_with_a_new_ticker() {
    SimulationConfig config = config(0.05, 0.2);

    SimulationConfig renamed = config.withTicker("ACME-001");

    assertThat(renamed.ticker()).isEqualTo("ACME-001");
    assertThat(renamed.startDate()).isEqualTo(config.startDate());
    assertThat(renamed.days()).isEqualTo(config.days());
    assertThat(renamed.paths()).isEqualTo(config.paths());
    assertThat(renamed.seed()).isEqualTo(config.seed());
    assertThat(renamed.initialPrice()).isEqualTo(config.initialPrice());
    assertThat(renamed.model()).isEqualTo(config.model());
  }

  @Test
  void keeps_the_price_model() {
    PriceModelSettings model = new GeometricBrownianMotionModel().settings(0.05, 0.2);

    SimulationConfig config = new SimulationConfig("ACME", START, 10, 3, 7L, 100.0, model);

    assertThat(config.model()).isEqualTo(model);
  }

  @Test
  void rejects_null_model() {
    assertThatThrownBy(() -> new SimulationConfig("ACME", START, 10, 3, 7L, 100.0, null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("model");
  }

  @ParameterizedTest
  @MethodSource("invalidTickers")
  void rejects_blank_ticker(String ticker) {
    assertThatThrownBy(() ->
            new SimulationConfig(ticker, START, 1, 1, 0L, 100.0, TestSimulations.gbm(0.0, 0.2)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("ticker");
  }

  static Stream<String> invalidTickers() {
    return Stream.of(null, "", "   ");
  }

  @Test
  void rejects_null_start_date() {
    assertThatThrownBy(() ->
            new SimulationConfig("ACME", null, 1, 1, 0L, 100.0, TestSimulations.gbm(0.0, 0.2)))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("startDate");
  }

  @Test
  void rejects_non_positive_days() {
    assertThatThrownBy(() ->
            new SimulationConfig("ACME", START, 0, 1, 0L, 100.0, TestSimulations.gbm(0.0, 0.2)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("days");
  }

  @Test
  void rejects_non_positive_paths() {
    assertThatThrownBy(() ->
            new SimulationConfig("ACME", START, 1, 0, 0L, 100.0, TestSimulations.gbm(0.0, 0.2)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("paths");
  }

  @ParameterizedTest
  @MethodSource("invalidPrices")
  void rejects_invalid_initial_price(double initialPrice) {
    assertThatThrownBy(() ->
            new SimulationConfig(
                "ACME", START, 1, 1, 0L, initialPrice, TestSimulations.gbm(0.0, 0.2)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("initialPrice");
  }

  static Stream<Double> invalidPrices() {
    return Stream.of(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY);
  }

  @Test
  void rejects_non_finite_drift() {
    assertThatThrownBy(() -> TestSimulations.gbm(Double.NaN, 0.2))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            e -> assertThat(e.parameter()).isEqualTo("annualDrift"));
  }

  @ParameterizedTest
  @MethodSource("invalidVolatilities")
  void rejects_invalid_volatility(double volatility) {
    assertThatThrownBy(() -> TestSimulations.gbm(0.0, volatility))
        .isInstanceOfSatisfying(
            InvalidStrategyParameterException.class,
            e -> assertThat(e.parameter()).isEqualTo("annualVolatility"));
  }

  static Stream<Double> invalidVolatilities() {
    return Stream.of(-0.1, Double.NaN, Double.NEGATIVE_INFINITY);
  }

  @ParameterizedTest
  @MethodSource("validVolatilities")
  void accepts_finite_non_negative_volatility(double volatility) {
    SimulationConfig config =
        new SimulationConfig("ACME", START, 1, 1, 0L, 100.0, TestSimulations.gbm(0.0, volatility));

    assertThat(Double.parseDouble(config.model().parameters().get("annualVolatility")))
        .isEqualTo(volatility);
  }

  private static SimulationConfig config(double drift, double volatility) {
    return new SimulationConfig(
        "ACME", START, 10, 3, 7L, 100.0, TestSimulations.gbm(drift, volatility));
  }

  static Stream<Double> validVolatilities() {
    return Stream.of(0.0, 0.5);
  }
}
