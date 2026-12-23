package com.simulator.api.mappers;

import static com.simulator.api.mappers.BacktestMapper.round;

import com.simulator.api.response.ForecastDto;
import com.simulator.api.response.ForecastParameterDto;
import com.simulator.api.response.ForecastStepDto;
import com.simulator.api.response.MetricUnitDto;
import com.simulator.api.response.PercentileBandDto;
import com.simulator.domain.engine.GeometricBrownianMotion;
import com.simulator.domain.engine.GjrGarchParameters;
import com.simulator.domain.forecast.Forecast;
import com.simulator.domain.forecast.ForecastFit;
import com.simulator.domain.forecast.ForecastStep;
import com.simulator.domain.forecast.PercentileBand;
import com.simulator.service.ForecastReport;
import java.util.List;

public final class ForecastMapper {

  private static final int PRICE_SCALE = 4;
  private static final int RATIO_SCALE = 6;

  private ForecastMapper() {}

  public static ForecastDto toResponse(ForecastReport report) {
    Forecast forecast = report.forecast();
    return new ForecastDto(
        report.simulationId(),
        report.ticker(),
        report.pathIndex(),
        forecast.session(),
        round(forecast.lastClose(), PRICE_SCALE),
        forecast.method().id(),
        forecast.steps().size(),
        toParameters(forecast.fit()),
        forecast.steps().stream().map(ForecastMapper::toStep).toList());
  }

  private static List<ForecastParameterDto> toParameters(ForecastFit fit) {
    return switch (fit) {
      case ForecastFit.Brownian brownian -> {
        GeometricBrownianMotion process = brownian.process();
        yield List.of(
            fraction("annualDrift", process.annualDrift()),
            fraction("annualVolatility", process.annualVolatility()));
      }
      case ForecastFit.GjrGarch garch -> {
        GjrGarchParameters parameters = garch.estimate().parameters();
        yield List.of(
            fraction("annualDrift", parameters.annualDrift()),
            fraction("longRunVolatility", parameters.longRunVolatility()),
            number("alpha", parameters.alpha()),
            number("beta", parameters.beta()),
            number("gamma", parameters.gamma()),
            number("degreesOfFreedom", parameters.degreesOfFreedom()));
      }
    };
  }

  private static ForecastParameterDto fraction(String id, double value) {
    return new ForecastParameterDto(id, MetricUnitDto.FRACTION, round(value, RATIO_SCALE));
  }

  private static ForecastParameterDto number(String id, double value) {
    return new ForecastParameterDto(id, MetricUnitDto.NUMBER, round(value, RATIO_SCALE));
  }

  private static ForecastStepDto toStep(ForecastStep step) {
    return new ForecastStepDto(
        step.date(),
        toBand(step.price(), PRICE_SCALE),
        toBand(step.annualizedVolatility(), RATIO_SCALE));
  }

  private static PercentileBandDto toBand(PercentileBand band, int scale) {
    return new PercentileBandDto(
        round(band.p5(), scale),
        round(band.p25(), scale),
        round(band.p50(), scale),
        round(band.p75(), scale),
        round(band.p95(), scale));
  }
}
