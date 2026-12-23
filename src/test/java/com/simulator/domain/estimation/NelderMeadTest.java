package com.simulator.domain.estimation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.within;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.ToDoubleFunction;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class NelderMeadTest {

  private static final int MAX_EVALUATIONS = 20_000;
  private static final double VALUE_TOLERANCE = 1e-10;
  private static final double POINT_TOLERANCE = 1e-7;

  private final NelderMead optimizer =
      new NelderMead(MAX_EVALUATIONS, VALUE_TOLERANCE, POINT_TOLERANCE);

  private static double quadratic(double[] x) {
    return Math.pow(x[0] - 1, 2) + 2 * Math.pow(x[1] + 2, 2) + 3 * Math.pow(x[2] - 3, 2);
  }

  private static double rosenbrock(double[] x) {
    return 100 * Math.pow(x[1] - x[0] * x[0], 2) + Math.pow(1 - x[0], 2);
  }

  @Test
  void finds_the_minimum_of_a_quadratic() {
    Minimum minimum =
        optimizer.minimize(
            NelderMeadTest::quadratic, new double[] {0, 0, 0}, new double[] {0.5, 0.5, 0.5});

    // 1e-4 queda muy por encima de la tolerancia de punto (1e-7) del optimizador.
    assertThat(minimum.point()).containsExactly(new double[] {1, -2, 3}, within(1e-4));
    assertThat(minimum.value()).isEqualTo(quadratic(minimum.point()));
    assertThat(minimum.converged()).isTrue();
    assertThat(minimum.evaluations()).isBetween(1, MAX_EVALUATIONS);
  }

  @Test
  void finds_the_minimum_of_rosenbrock() {
    Minimum minimum =
        optimizer.minimize(
            NelderMeadTest::rosenbrock, new double[] {-1.2, 1}, new double[] {0.5, 0.5});

    // El valle curvo y casi plano admite menos precisión en el punto que la cuadrática.
    assertThat(minimum.point()).containsExactly(new double[] {1, 1}, within(1e-3));
    assertThat(minimum.converged()).isTrue();
  }

  @Test
  void does_not_stop_on_a_symmetric_simplex() {
    // Los dos vértices iniciales (-0,5 y 0,5) valen lo mismo: solo el tamaño delata que falta.
    Minimum minimum = optimizer.minimize(x -> x[0] * x[0], new double[] {-0.5}, new double[] {1.0});

    assertThat(minimum.point()).containsExactly(new double[] {0}, within(1e-4));
    assertThat(minimum.converged()).isTrue();
  }

  @Test
  void treats_infinite_and_nan_values_as_infeasible() {
    ToDoubleFunction<double[]> objective =
        x -> {
          if (x[0] < -1) {
            return Double.POSITIVE_INFINITY;
          }
          return x[0] < 0 ? Double.NaN : Math.pow(x[0] - 0.1, 2);
        };

    Minimum minimum = optimizer.minimize(objective, new double[] {1}, new double[] {0.5});

    assertThat(minimum.point()).containsExactly(new double[] {0.1}, within(1e-4));
    assertThat(minimum.value()).isFinite();
    assertThat(minimum.converged()).isTrue();
  }

  @Test
  void a_flat_objective_converges() {
    Minimum minimum = optimizer.minimize(x -> 4.2, new double[] {1, 2}, new double[] {0.5, 0.5});

    assertThat(minimum.converged()).isTrue();
    assertThat(minimum.value()).isEqualTo(4.2);
  }

  @Test
  void reports_no_convergence_when_the_evaluations_run_out() {
    double[] start = {-1.2, 1};
    AtomicInteger calls = new AtomicInteger();

    Minimum minimum =
        new NelderMead(10, VALUE_TOLERANCE, POINT_TOLERANCE)
            .minimize(
                x -> {
                  calls.incrementAndGet();
                  return rosenbrock(x);
                },
                start,
                new double[] {0.5, 0.5});

    assertThat(minimum.converged()).isFalse();
    assertThat(minimum.point()).hasSize(2);
    assertThat(minimum.point()[0]).isFinite();
    assertThat(minimum.point()[1]).isFinite();
    assertThat(minimum.value()).isLessThanOrEqualTo(rosenbrock(start));
    // Margen de dimensión + 2 para cerrar la iteración en curso.
    assertThat(minimum.evaluations()).isEqualTo(calls.get()).isLessThanOrEqualTo(10 + 2 + 2);
  }

  @Test
  void same_input_same_result() {
    double[] start = {-1.2, 1};
    double[] steps = {0.5, 0.5};

    Minimum first = optimizer.minimize(NelderMeadTest::rosenbrock, start, steps);
    Minimum second = optimizer.minimize(NelderMeadTest::rosenbrock, start, steps);

    assertThat(second.point()).containsExactly(first.point());
    assertThat(second.value()).isEqualTo(first.value());
    assertThat(second.evaluations()).isEqualTo(first.evaluations());
    assertThat(second.converged()).isEqualTo(first.converged());
  }

  @Test
  void does_not_modify_the_start() {
    double[] start = {0, 0, 0};

    optimizer.minimize(NelderMeadTest::quadratic, start, new double[] {0.5, 0.5, 0.5});

    assertThat(start).containsExactly(0, 0, 0);
  }

  @Test
  void the_result_is_immutable() {
    double[] source = {1, 2};
    Minimum minimum = new Minimum(source, 0.5, 3, true);

    source[0] = 99;
    minimum.point()[1] = 99;

    assertThat(minimum.point()).containsExactly(1, 2);
  }

  static Stream<Arguments> invalidArguments() {
    double[] start = {1};
    double[] steps = {0.5};
    ToDoubleFunction<double[]> square = x -> x[0] * x[0];
    return Stream.of(
        Arguments.of(
            "empty start",
            MAX_EVALUATIONS,
            VALUE_TOLERANCE,
            POINT_TOLERANCE,
            square,
            new double[0],
            new double[0]),
        Arguments.of(
            "steps of another length",
            MAX_EVALUATIONS,
            VALUE_TOLERANCE,
            POINT_TOLERANCE,
            square,
            start,
            new double[] {0.5, 0.5}),
        Arguments.of(
            "zero step",
            MAX_EVALUATIONS,
            VALUE_TOLERANCE,
            POINT_TOLERANCE,
            square,
            start,
            new double[] {0}),
        invalidStartValue("NaN start value", Double.NaN),
        invalidStartValue("positive infinite start value", Double.POSITIVE_INFINITY),
        invalidStartValue("negative infinite start value", Double.NEGATIVE_INFINITY),
        Arguments.of("no evaluations", 0, VALUE_TOLERANCE, POINT_TOLERANCE, square, start, steps),
        Arguments.of(
            "zero value tolerance", MAX_EVALUATIONS, 0.0, POINT_TOLERANCE, square, start, steps),
        Arguments.of(
            "negative value tolerance",
            MAX_EVALUATIONS,
            -1e-10,
            POINT_TOLERANCE,
            square,
            start,
            steps),
        Arguments.of(
            "zero point tolerance", MAX_EVALUATIONS, VALUE_TOLERANCE, 0.0, square, start, steps),
        Arguments.of(
            "negative point tolerance",
            MAX_EVALUATIONS,
            VALUE_TOLERANCE,
            -1e-7,
            square,
            start,
            steps));
  }

  private static Arguments invalidStartValue(String name, double value) {
    ToDoubleFunction<double[]> objective = x -> value;
    return Arguments.of(
        name,
        MAX_EVALUATIONS,
        VALUE_TOLERANCE,
        POINT_TOLERANCE,
        objective,
        new double[] {1},
        new double[] {0.5});
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidArguments")
  void rejects_invalid_arguments(
      String name,
      int maxEvaluations,
      double valueTolerance,
      double pointTolerance,
      ToDoubleFunction<double[]> objective,
      double[] start,
      double[] steps) {
    assertThatIllegalArgumentException()
        .isThrownBy(() ->
            new NelderMead(maxEvaluations, valueTolerance, pointTolerance)
                .minimize(objective, start, steps));
  }
}
