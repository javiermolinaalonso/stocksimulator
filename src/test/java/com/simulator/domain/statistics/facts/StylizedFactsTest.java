package com.simulator.domain.statistics.facts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.model.Candle;
import com.simulator.support.TestCandles;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class StylizedFactsTest {

  private static final List<Candle> CANDLES = TestCandles.simulated(1, 60).getFirst();

  static <T extends FactSection> T section(StylizedFacts facts, Class<T> type) {
    return facts.sections().stream().filter(type::isInstance).map(type::cast).findFirst().get();
  }

  @Test
  void reliable_returns_is_five_years_of_sessions() {
    assertThat(StylizedFacts.RELIABLE_RETURNS).isEqualTo(1260);
  }

  @Test
  void sections_in_report_order() {
    StylizedFacts facts = StylizedFacts.of(List.of(CANDLES));

    assertThat(facts.returns()).isEqualTo(CANDLES.size() - 1);
    assertThat(facts.sections())
        .extracting(Object::getClass)
        .containsExactly(
            ReturnDistribution.class,
            ReturnMemory.class,
            LeverageEffect.class,
            GapsAndVolume.class);
  }

  @Test
  void single_path_report_equals_its_sections() {
    List<ReturnSeries> paths = List.of(ReturnSeries.of(CANDLES));

    StylizedFacts facts = StylizedFacts.of(List.of(CANDLES));

    assertThat(facts.sections())
        .containsExactly(
            ReturnDistribution.of(paths),
            ReturnMemory.of(paths),
            LeverageEffect.of(paths),
            GapsAndVolume.of(paths));
  }

  @Test
  void mean_report_uses_every_path() {
    List<List<Candle>> paths = TestCandles.simulated(3, 60);
    double[] skewness =
        paths.stream()
            .map(path -> StylizedFacts.of(List.of(path)))
            .mapToDouble(facts -> section(facts, ReturnDistribution.class).skewness())
            .toArray();

    StylizedFacts mean = StylizedFacts.of(paths);

    // Suma en orden de camino dividida por el número de caminos (CA-7), bit a bit.
    assertThat(section(mean, ReturnDistribution.class).skewness())
        .isEqualTo((skewness[0] + skewness[1] + skewness[2]) / 3);
    // n es el de un camino, no el de los tres juntos.
    assertThat(mean.returns()).isEqualTo(59);
  }

  static Stream<Arguments> sampleSizes() {
    return Stream.of(Arguments.of(1260, 1259, true), Arguments.of(1261, 1260, false));
  }

  // CA-8: menos de 1260 rendimientos (≈ 5 años de 252 sesiones) es muestra corta. Velas planas
  // porque solo importa el número de rendimientos y así no se ejecuta el motor.
  @ParameterizedTest(name = "{0} candles → n = {1}, short = {2}")
  @MethodSource("sampleSizes")
  void short_sample_threshold(int candles, int returns, boolean shortSample) {
    StylizedFacts facts = StylizedFacts.of(List.of(TestCandles.flat(candles, 100)));

    assertThat(facts.returns()).isEqualTo(returns);
    assertThat(facts.shortSample()).isEqualTo(shortSample);
  }

  @Test
  void rejects_empty_paths() {
    assertThatThrownBy(() -> StylizedFacts.of(List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_paths_of_different_length() {
    List<List<Candle>> paths = List.of(TestCandles.flat(10, 100), TestCandles.flat(11, 100));

    assertThatThrownBy(() -> StylizedFacts.of(paths)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void rejects_null() {
    assertThatThrownBy(() -> StylizedFacts.of(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void is_deterministic() {
    List<List<Candle>> paths = TestCandles.simulated(2, 60);

    assertThat(StylizedFacts.of(paths)).isEqualTo(StylizedFacts.of(paths));
  }
}
