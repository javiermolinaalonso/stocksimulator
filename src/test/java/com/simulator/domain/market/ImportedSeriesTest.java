package com.simulator.domain.market;

import static com.simulator.support.TestMarketData.AAPL_CANDLES;
import static com.simulator.support.TestMarketData.id;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.junit.jupiter.api.Named.named;

import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.SimulatedPath;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class ImportedSeriesTest {

  private static final AssetOrigin.Imported APPLE =
      new AssetOrigin.Imported("AAPL", "Apple Inc.", "USD");

  @Test
  void builds_a_single_path_result_from_the_candles() {
    SimulationResult result = ImportedSeries.toResult(id(7), "AAPL-001", APPLE, AAPL_CANDLES);

    assertThat(result.id()).isEqualTo(id(7));
    // El ticker es el nombre guardado en la watchlist, no el símbolo de la fuente.
    assertThat(result.config())
        .isEqualTo(
            new SimulationConfig(
                "AAPL-001",
                LocalDate.of(2025, 1, 2),
                4,
                1,
                0L,
                100.0,
                TestSimulations.gbm(0.0, 0.0)));
    assertThat(result.paths()).containsExactly(new SimulatedPath(0, AAPL_CANDLES));
    assertThat(result.origin()).isSameAs(APPLE);
  }

  @Test
  void keeps_a_null_currency() {
    AssetOrigin.Imported withoutCurrency = new AssetOrigin.Imported("AAPL", "AAPL", null);

    SimulationResult result = ImportedSeries.toResult(id(7), "AAPL", withoutCurrency, AAPL_CANDLES);

    assertThat(result.origin()).isEqualTo(withoutCurrency);
    assertThat(((AssetOrigin.Imported) result.origin()).currency()).isNull();
  }

  // Los records comparan los double con Double.compare: la igualdad es bit a bit.
  @Test
  void equal_inputs_give_equal_results() {
    SimulationResult first = ImportedSeries.toResult(id(7), "AAPL", APPLE, AAPL_CANDLES);
    SimulationResult second = ImportedSeries.toResult(id(7), "AAPL", APPLE, AAPL_CANDLES);

    assertThat(second).isEqualTo(first);
  }

  @Test
  void rejects_empty_candles() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> ImportedSeries.toResult(id(7), "AAPL", APPLE, List.of()))
        .withMessageContaining("candles");
  }

  static Stream<Named<ThrowingCallable>> missingArguments() {
    return Stream.of(
        named("id", () -> ImportedSeries.toResult(null, "AAPL", APPLE, AAPL_CANDLES)),
        named("origin", () -> ImportedSeries.toResult(id(7), "AAPL", null, AAPL_CANDLES)),
        named("candles", () -> ImportedSeries.toResult(id(7), "AAPL", APPLE, null)));
  }

  @ParameterizedTest
  @MethodSource("missingArguments")
  void rejects_missing_arguments(ThrowingCallable call) {
    assertThatNullPointerException().isThrownBy(call);
  }
}
