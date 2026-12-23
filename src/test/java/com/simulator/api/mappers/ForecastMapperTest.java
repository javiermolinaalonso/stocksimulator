package com.simulator.api.mappers;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.api.response.ForecastDto;
import com.simulator.api.response.ForecastParameterDto;
import com.simulator.api.response.ForecastStepDto;
import com.simulator.api.response.MetricUnitDto;
import com.simulator.api.response.PercentileBandDto;
import com.simulator.domain.engine.GeometricBrownianMotion;
import com.simulator.domain.engine.GjrGarchParameters;
import com.simulator.domain.estimation.GjrGarchEstimate;
import com.simulator.domain.forecast.Forecast;
import com.simulator.domain.forecast.ForecastFit;
import com.simulator.domain.forecast.ForecastMethod;
import com.simulator.domain.forecast.ForecastStep;
import com.simulator.domain.forecast.PercentileBand;
import com.simulator.service.ForecastReport;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ForecastMapperTest {

  private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000042");
  private static final LocalDate SESSION = LocalDate.parse("2026-03-02");
  private static final LocalDate NEXT = LocalDate.parse("2026-03-03");
  private static final LocalDate AFTER_NEXT = LocalDate.parse("2026-03-04");

  private static final ForecastFit BROWNIAN =
      new ForecastFit.Brownian(new GeometricBrownianMotion(-0.0712345678, 0.2198765432));

  private static final ForecastFit GARCH =
      new ForecastFit.GjrGarch(
          new GjrGarchEstimate(
              new GjrGarchParameters(
                  0.0812345678,
                  0.2012345678,
                  0.0512345678,
                  0.8912345678,
                  0.0612345678,
                  7.123456789),
              0.0001,
              1234.5,
              300));

  private static final ForecastStep FIRST_STEP =
      new ForecastStep(
          NEXT,
          new PercentileBand(98.111111, 100.222222, 101.234567, 102.444444, 104.555555),
          new PercentileBand(0.11111111, 0.22222222, 0.25123456, 0.33333333, 0.44444444));

  private static final ForecastStep SECOND_STEP =
      new ForecastStep(
          AFTER_NEXT,
          new PercentileBand(97.0, 99.5, 101.5, 103.5, 106.0),
          new PercentileBand(0.1, 0.2, 0.25, 0.3, 0.5));

  private static ForecastDto map(ForecastMethod method, ForecastFit fit, ForecastStep... steps) {
    Forecast forecast = new Forecast(method, SESSION, 101.23456789, fit, List.of(steps));
    return ForecastMapper.toResponse(new ForecastReport(ID, "ACME", 1, forecast));
  }

  private static ForecastParameterDto fraction(String id, double value) {
    return new ForecastParameterDto(id, MetricUnitDto.FRACTION, value);
  }

  private static ForecastParameterDto number(String id, double value) {
    return new ForecastParameterDto(id, MetricUnitDto.NUMBER, value);
  }

  @Test
  void maps_a_brownian_forecast() {
    ForecastDto dto = map(ForecastMethod.GBM, BROWNIAN, FIRST_STEP, SECOND_STEP);

    assertThat(dto)
        .isEqualTo(
            new ForecastDto(
                ID,
                "ACME",
                1,
                SESSION,
                101.2346,
                "gbm",
                2,
                List.of(fraction("annualDrift", -0.071235), fraction("annualVolatility", 0.219877)),
                List.of(
                    new ForecastStepDto(
                        NEXT,
                        new PercentileBandDto(98.1111, 100.2222, 101.2346, 102.4444, 104.5556),
                        new PercentileBandDto(0.111111, 0.222222, 0.251235, 0.333333, 0.444444)),
                    new ForecastStepDto(
                        AFTER_NEXT,
                        new PercentileBandDto(97.0, 99.5, 101.5, 103.5, 106.0),
                        new PercentileBandDto(0.1, 0.2, 0.25, 0.3, 0.5)))));
  }

  @Test
  void maps_a_garch_forecast() {
    ForecastDto dto = map(ForecastMethod.GJR_GARCH_T, GARCH, FIRST_STEP);

    assertThat(dto.model()).isEqualTo("gjr-garch-t");
    assertThat(dto.horizon()).isEqualTo(1);
    assertThat(dto.parameters())
        .containsExactly(
            fraction("annualDrift", 0.081235),
            fraction("longRunVolatility", 0.201235),
            number("alpha", 0.051235),
            number("beta", 0.891235),
            number("gamma", 0.061235),
            number("degreesOfFreedom", 7.123457));
  }

  @Test
  void rounds_prices_to_4_decimals_and_the_rest_to_6() {
    ForecastDto dto = map(ForecastMethod.GJR_GARCH_T, GARCH, FIRST_STEP);

    ForecastStepDto step = dto.steps().getFirst();
    assertThat(dto.lastClose()).isEqualTo(101.2346);
    assertThat(step.price().p50()).isEqualTo(101.2346);
    assertThat(step.volatility().p50()).isEqualTo(0.251235);
    assertThat(dto.parameters())
        .filteredOn(parameter -> parameter.id().equals("alpha"))
        .extracting(ForecastParameterDto::value)
        .containsExactly(0.051235);
  }

  // Cada banda cruza una frontera de redondeo con diferencias de 1e-9.
  @Test
  void keeps_the_percentiles_ordered_after_rounding() {
    ForecastStep tight =
        new ForecastStep(
            NEXT,
            new PercentileBand(
                101.234549998, 101.234549999, 101.234550000, 101.234550001, 101.234550002),
            new PercentileBand(0.251234498, 0.251234499, 0.251234500, 0.251234501, 0.251234502));

    ForecastStepDto step = map(ForecastMethod.GBM, BROWNIAN, tight).steps().getFirst();

    for (PercentileBandDto band : List.of(step.price(), step.volatility())) {
      assertThat(List.of(band.p5(), band.p25(), band.p50(), band.p75(), band.p95())).isSorted();
    }
  }
}
