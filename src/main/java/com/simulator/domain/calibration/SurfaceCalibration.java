package com.simulator.domain.calibration;

import com.simulator.domain.model.Candle;
import com.simulator.domain.option.EquitySurfaceProfile;
import com.simulator.domain.option.ImpliedVolatilitySurfaces;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public final class SurfaceCalibration {

  private record Prepared(PreparedSnapshot snapshot, List<Candle> candles) {}

  private final ContractScreen screen;

  public SurfaceCalibration(ContractScreen screen) {
    this.screen = Objects.requireNonNull(screen, "screen");
  }

  public ComparisonSummary evaluate(List<CalibrationSample> samples, EquitySurfaceProfile profile) {
    return summarize(prepare(samples, profile.dividendYield()), profile);
  }

  public CalibrationResult calibrate(
      List<CalibrationSample> samples,
      Set<String> fitSymbols,
      CalibrationGrid grid,
      EquitySurfaceProfile baseline) {
    List<CalibrationSample> fitSamples =
        samples.stream().filter(sample -> fitSymbols.contains(sample.snapshot().symbol())).toList();
    List<CalibrationSample> validationSamples =
        samples.stream()
            .filter(sample -> !fitSymbols.contains(sample.snapshot().symbol()))
            .toList();
    require(!fitSamples.isEmpty(), "no hay instantáneas de ajuste entre las muestras");
    List<EquitySurfaceProfile> profiles = grid.profiles(baseline.dividendYield());
    require(!profiles.isEmpty(), "la rejilla no contiene ningún perfil válido");

    // q ya no varía con el perfil, así que la inversión de IV (la parte cara) se hace una vez.
    List<Prepared> fit = prepare(fitSamples, baseline.dividendYield());
    List<Prepared> validation = prepare(validationSamples, baseline.dividendYield());

    EquitySurfaceProfile best = null;
    ComparisonSummary bestFit = null;
    for (EquitySurfaceProfile profile : profiles) {
      ComparisonSummary candidate = summarize(fit, profile);
      // Mínimo estricto: ante un empate se queda el primer perfil de la rejilla.
      if (bestFit == null || error(candidate) < error(bestFit)) {
        best = profile;
        bestFit = candidate;
      }
    }
    return new CalibrationResult(
        baseline,
        best,
        summarize(fit, baseline),
        bestFit,
        summarize(validation, baseline),
        summarize(validation, best),
        profiles.size());
  }

  private List<Prepared> prepare(List<CalibrationSample> samples, double defaultDividendYield) {
    List<Prepared> prepared = new ArrayList<>();
    for (CalibrationSample sample : samples) {
      prepared.add(
          new Prepared(
              MarketQuotes.prepare(sample.snapshot(), sample.curve(), defaultDividendYield, screen),
              sample.candles()));
    }
    return prepared;
  }

  private static ComparisonSummary summarize(
      List<Prepared> prepared, EquitySurfaceProfile profile) {
    ImpliedVolatilitySurfaces surfaces = new ImpliedVolatilitySurfaces(profile);
    return ComparisonSummary.of(
        prepared.stream()
            .map(item -> SurfaceComparison.compare(item.snapshot(), item.candles(), surfaces))
            .toList());
  }

  private static double error(ComparisonSummary summary) {
    return summary.overall().vegaWeightedSquaredError();
  }

  private static void require(boolean condition, String message) {
    if (!condition) {
      throw new IllegalArgumentException(message);
    }
  }
}
