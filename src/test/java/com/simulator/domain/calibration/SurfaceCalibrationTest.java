package com.simulator.domain.calibration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.model.Candle;
import com.simulator.domain.option.CandleVolatility;
import com.simulator.domain.option.EquitySurfaceProfile;
import com.simulator.domain.option.ImpliedVolatilitySurfaces;
import com.simulator.domain.rates.RateCurve;
import com.simulator.support.TestMarketSnapshots;
import com.simulator.support.TestOptionSeries;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SurfaceCalibrationTest {

  private static final int SESSION = 300;
  private static final double SPY_DIVIDEND = 0.013;
  private static final double XLF_DIVIDEND = 0.02;
  private static final double EXACT_FIT = 1e-12;
  private static final double CLEARLY_WORSE = 1e-8;

  private static final EquitySurfaceProfile TRUE_PROFILE =
      new EquitySurfaceProfile(0.03, 3.0, 0.10, 0.45, 0.0);
  private static final RateCurve CURVE =
      RateCurve.of(List.of(new RateCurve.Node(91 / 365.0, 0.043), new RateCurve.Node(5.0, 0.046)));
  private static final ContractScreen SCREEN = new ContractScreen(0.25);
  private static final SurfaceCalibration CALIBRATION = new SurfaceCalibration(SCREEN);

  private static final CalibrationGrid GRID =
      new CalibrationGrid(
          List.of(0.02, 0.03), List.of(3.0, 5.0), List.of(0.0, 0.1), List.of(0.30, 0.45));
  private static final Set<String> FIT_SYMBOLS = Set.of("SPY", "XLF");

  private static final List<Candle> SPY_CANDLES = TestOptionSeries.asymmetric(0.008, 0.012, 320);
  private static final List<Candle> XLF_CANDLES =
      TestOptionSeries.constantMagnitude(0.18, 320, 11L);
  private static final List<Candle> IWM_CANDLES =
      TestOptionSeries.constantMagnitude(0.25, 320, 13L);

  private static CalibrationSample sample(
      String symbol, List<Candle> candles, double pricingDividend, Double snapshotDividend) {
    MarketSnapshot snapshot =
        TestMarketSnapshots.fromProfile(
            symbol, candles, SESSION, TRUE_PROFILE, CURVE, pricingDividend, snapshotDividend);
    return new CalibrationSample(snapshot, candles, CURVE);
  }

  private static List<CalibrationSample> samples() {
    return samples(SPY_DIVIDEND, XLF_DIVIDEND);
  }

  private static List<CalibrationSample> samples(Double spyDividend, Double xlfDividend) {
    return List.of(
        sample("SPY", SPY_CANDLES, SPY_DIVIDEND, spyDividend),
        sample("XLF", XLF_CANDLES, XLF_DIVIDEND, xlfDividend),
        sample("IWM", IWM_CANDLES, 0.0, null));
  }

  private static EquitySurfaceProfile baseline(double dividend) {
    EquitySurfaceProfile standard = EquitySurfaceProfile.standard();
    return new EquitySurfaceProfile(
        standard.volatilityRiskPremium(),
        standard.meanReversionSpeed(),
        standard.minSkew(),
        standard.maxSkew(),
        dividend);
  }

  private static CalibrationResult calibrate(List<CalibrationSample> samples, double dividend) {
    return CALIBRATION.calibrate(samples, FIT_SYMBOLS, GRID, baseline(dividend));
  }

  private static double semideviationRatio(List<Candle> candles) {
    return CandleVolatility.at(candles, SESSION).semideviationRatio();
  }

  @Test
  void recovers_the_true_profile() {
    CalibrationResult result = calibrate(samples(), 0.0);

    EquitySurfaceProfile best = result.best();
    assertThat(best.volatilityRiskPremium()).isEqualTo(0.03);
    assertThat(best.meanReversionSpeed()).isEqualTo(3.0);
    for (List<Candle> candles : List.of(SPY_CANDLES, XLF_CANDLES, IWM_CANDLES)) {
      double ratio = semideviationRatio(candles);
      assertThat(best.parametersFor(ratio)).isEqualTo(TRUE_PROFILE.parametersFor(ratio));
    }
    assertThat(result.bestFit().overall().vegaWeightedSquaredError()).isLessThan(EXACT_FIT);
    assertThat(result.evaluatedProfiles()).isEqualTo(16);
  }

  @Test
  void uses_the_market_dividend_of_each_snapshot() {
    CalibrationResult withMarketDividend = calibrate(samples(), 0.0);
    CalibrationResult withoutMarketDividend = calibrate(samples(null, null), 0.0);

    assertThat(withMarketDividend.bestFit().overall().vegaWeightedSquaredError())
        .isLessThan(EXACT_FIT);
    assertThat(withMarketDividend.bestFit().snapshotsWithMarketDividend()).isEqualTo(2);
    assertThat(withoutMarketDividend.bestFit().overall().vegaWeightedSquaredError())
        .isGreaterThan(CLEARLY_WORSE);
    assertThat(withoutMarketDividend.bestFit().snapshotsWithMarketDividend()).isZero();
  }

  @Test
  void missing_dividend_uses_the_baseline_dividend() {
    CalibrationResult matching = calibrate(samples(), 0.0);
    CalibrationResult mismatched = calibrate(samples(), 0.02);

    assertThat(matching.bestValidation().overall().vegaWeightedSquaredError())
        .isLessThan(EXACT_FIT);
    assertThat(mismatched.bestValidation().overall().vegaWeightedSquaredError())
        .isGreaterThan(CLEARLY_WORSE);
  }

  @Test
  void best_keeps_the_baseline_dividend() {
    CalibrationResult result = calibrate(samples(), 0.02);

    assertThat(result.baseline().dividendYield()).isEqualTo(0.02);
    assertThat(result.best().dividendYield()).isEqualTo(result.baseline().dividendYield());
  }

  @Test
  void fit_error_drops_against_the_current_profile() {
    CalibrationResult result = calibrate(samples(), 0.0);

    assertThat(result.bestFit().overall().meanAbsoluteError())
        .isLessThan(result.baselineFit().overall().meanAbsoluteError());
  }

  @Test
  void validation_is_reported_separately_and_also_improves() {
    CalibrationResult result = calibrate(samples(), 0.0);

    assertThat(result.bestValidation().bySymbol()).containsOnlyKeys("IWM");
    assertThat(result.baselineValidation().bySymbol()).containsOnlyKeys("IWM");
    assertThat(result.bestFit().bySymbol()).containsOnlyKeys("SPY", "XLF");
    assertThat(result.bestValidation().overall().meanAbsoluteError())
        .isLessThan(result.baselineValidation().overall().meanAbsoluteError());
  }

  @Test
  void deterministic() {
    List<CalibrationSample> samples = samples();
    List<CalibrationSample> shuffled = new ArrayList<>(samples);
    Collections.shuffle(shuffled, new Random(5));

    CalibrationResult first = calibrate(samples, 0.0);

    assertThat(calibrate(samples, 0.0)).isEqualTo(first);
    assertThat(calibrate(shuffled, 0.0)).isEqualTo(first);
  }

  @Test
  void ties_keep_the_first_profile_of_the_grid() {
    // Con la razón de SPY el skew queda en el máximo: el mínimo no actúa y sus perfiles empatan.
    assertThat(semideviationRatio(SPY_CANDLES) - 1.0).isGreaterThan(0.45);
    List<CalibrationSample> samples = samples();
    Set<String> spyOnly = Set.of("SPY");
    CalibrationGrid ascending =
        new CalibrationGrid(List.of(0.03), List.of(3.0), List.of(0.0, 0.1), List.of(0.45));
    CalibrationGrid descending =
        new CalibrationGrid(List.of(0.03), List.of(3.0), List.of(0.1, 0.0), List.of(0.45));

    EquitySurfaceProfile first =
        CALIBRATION.calibrate(samples, spyOnly, ascending, baseline(0.0)).best();
    EquitySurfaceProfile second =
        CALIBRATION.calibrate(samples, spyOnly, descending, baseline(0.0)).best();

    assertThat(first.minSkew()).isEqualTo(0.0);
    assertThat(second.minSkew()).isEqualTo(0.1);
  }

  @Test
  void rejects_an_empty_fit_set() {
    List<CalibrationSample> samples = samples();

    assertThatThrownBy(() -> CALIBRATION.calibrate(samples, Set.of(), GRID, baseline(0.0)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("no hay instantáneas de ajuste");
    assertThatThrownBy(() -> CALIBRATION.calibrate(samples, Set.of("QQQ"), GRID, baseline(0.0)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("no hay instantáneas de ajuste");
  }

  @Test
  void evaluate_matches_the_summary_of_the_comparisons() {
    EquitySurfaceProfile profile = new EquitySurfaceProfile(0.025, 4.0, 0.05, 0.40, 0.011);
    List<CalibrationSample> samples = samples();
    ImpliedVolatilitySurfaces surfaces = new ImpliedVolatilitySurfaces(profile);
    List<SnapshotComparison> comparisons =
        samples.stream()
            .map(sample ->
                SurfaceComparison.compare(
                    MarketQuotes.prepare(
                        sample.snapshot(), sample.curve(), profile.dividendYield(), SCREEN),
                    sample.candles(),
                    surfaces))
            .toList();

    ComparisonSummary evaluated = CALIBRATION.evaluate(samples, profile);

    assertThat(evaluated).isEqualTo(ComparisonSummary.of(comparisons));
    assertThat(evaluated.overall().count()).isPositive();
  }
}
