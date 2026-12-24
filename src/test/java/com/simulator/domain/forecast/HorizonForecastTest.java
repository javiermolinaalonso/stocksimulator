package com.simulator.domain.forecast;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.simulator.domain.model.Candle;
import com.simulator.support.TestCandles;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class HorizonForecastTest {

  private static final List<Candle> CANDLES =
      TestCandles.closingAt(100.0, 101.0, 102.0, 103.0, 104.0);
  private static final PriceDistribution DISTRIBUTION = PriceDistribution.of(new double[] {100.0});

  @Test
  void cut_is_the_last_known_candle_and_expiry_the_last_future_one() {
    HorizonForecast forecast =
        new HorizonForecast(CANDLES.subList(0, 3), DISTRIBUTION, CANDLES.subList(3, 5));

    assertThat(forecast.cut()).isEqualTo(CANDLES.get(2));
    assertThat(forecast.cutIndex()).isEqualTo(2);
    assertThat(forecast.expiry()).isEqualTo(CANDLES.get(4));
    assertThat(forecast.horizon()).isEqualTo(2);
  }

  @ParameterizedTest
  @CsvSource({"0, 3, 5", "3, 3, 3"})
  void rejects_empty_history_or_future(int historySize, int futureFrom, int futureTo) {
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            new HorizonForecast(
                CANDLES.subList(0, historySize),
                DISTRIBUTION,
                CANDLES.subList(futureFrom, futureTo)));
  }

  // La historia acaba en la vela 2: un futuro que empiece en ella o antes la solapa.
  @ParameterizedTest
  @ValueSource(ints = {2, 1})
  void rejects_a_future_that_does_not_start_after_the_cut(int futureFrom) {
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            new HorizonForecast(
                CANDLES.subList(0, 3), DISTRIBUTION, CANDLES.subList(futureFrom, 5)));
  }
}
