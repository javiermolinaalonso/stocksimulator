package com.simulator.domain.estimation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;

import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class LogGammaTest {

  // Relativa, con suelo absoluto para los ceros de lnΓ en 1 y 2.
  private static final double TOLERANCE = 1e-12;

  static Stream<Arguments> knownValues() {
    return Stream.of(
        Arguments.of(1.0, 0.0),
        Arguments.of(2.0, 0.0),
        Arguments.of(5.0, Math.log(24)),
        Arguments.of(1.5, Math.log(Math.sqrt(Math.PI) / 2)),
        Arguments.of(11.0, Math.log(3_628_800)));
  }

  @ParameterizedTest
  @MethodSource("knownValues")
  void matches_known_values(double x, double expected) {
    assertThat(LogGamma.of(x)).isCloseTo(expected, within(tolerance(expected)));
  }

  @ParameterizedTest
  @ValueSource(doubles = {1.0, 1.7, 3.5, 12.25, 50.5})
  void satisfies_the_recurrence(double x) {
    double expected = LogGamma.of(x) + Math.log(x);

    assertThat(LogGamma.of(x + 1)).isCloseTo(expected, within(tolerance(expected)));
  }

  @ParameterizedTest
  @ValueSource(doubles = {0, -1, Double.NaN})
  void rejects_values_that_are_not_positive(double x) {
    assertThatIllegalArgumentException().isThrownBy(() -> LogGamma.of(x));
  }

  private static double tolerance(double expected) {
    return Math.max(TOLERANCE, Math.abs(expected) * TOLERANCE);
  }
}
