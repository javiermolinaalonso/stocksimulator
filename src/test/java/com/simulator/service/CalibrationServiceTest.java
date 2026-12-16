package com.simulator.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.calibration.CalibrationGrid;
import com.simulator.domain.calibration.CalibrationResult;
import com.simulator.domain.calibration.CalibrationSample;
import com.simulator.domain.calibration.ComparisonSummary;
import com.simulator.domain.calibration.ContractScreen;
import com.simulator.domain.calibration.MarketSnapshot;
import com.simulator.domain.calibration.SnapshotStatus;
import com.simulator.domain.calibration.SurfaceCalibration;
import com.simulator.domain.model.Candle;
import com.simulator.domain.option.EquitySurfaceProfile;
import com.simulator.domain.rates.RateCurve;
import com.simulator.domain.rates.RateQuote;
import com.simulator.domain.rates.RateSeries;
import com.simulator.persistence.InMemorySimulationRepository;
import com.simulator.service.properties.CalibrationProperties;
import com.simulator.service.properties.OptionChainProperties;
import com.simulator.service.properties.OptionSurfaceProperties;
import com.simulator.service.properties.SimulationProperties;
import com.simulator.support.FakeMarketSnapshotRepository;
import com.simulator.support.FakeRateCurveRepository;
import com.simulator.support.TestMarketData;
import com.simulator.support.TestMarketSnapshots;
import com.simulator.support.TestOptionSeries;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(value = 120, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class CalibrationServiceTest {

  private static final int SESSION = 300;
  private static final int RETURNS = 350;
  private static final double FALLBACK_RATE = 0.04;
  private static final double SPY_DIVIDEND = 0.013;
  private static final double PROFILE_DIVIDEND = 0.02;
  private static final double MAX_SPREAD = 0.25;

  private static final EquitySurfaceProfile TRUE_PROFILE =
      new EquitySurfaceProfile(0.03, 3.0, 0.10, 0.45, 0.0);
  private static final List<String> FIT_SYMBOLS = List.of("SPY", "XLF");

  private static final List<Candle> SPY_CANDLES =
      TestOptionSeries.asymmetric(0.008, 0.012, RETURNS);
  private static final List<Candle> XLF_CANDLES =
      TestOptionSeries.constantMagnitude(0.18, RETURNS, 11L);
  private static final List<Candle> IWM_CANDLES =
      TestOptionSeries.constantMagnitude(0.25, RETURNS, 13L);

  private static final CalibrationProperties.Grid GRID =
      new CalibrationProperties.Grid(
          List.of(0.02, 0.03), List.of(3.0, 5.0), List.of(0.0, 0.1), List.of(0.30, 0.45));
  private static final CalibrationProperties CALIBRATION_PROPERTIES =
      new CalibrationProperties(FIT_SYMBOLS, MAX_SPREAD, GRID);
  private static final SurfaceCalibration CALIBRATION =
      new SurfaceCalibration(new ContractScreen(MAX_SPREAD));

  private final FakeMarketSnapshotRepository snapshots = new FakeMarketSnapshotRepository();
  private final FakeRateCurveRepository rateStore = new FakeRateCurveRepository();
  private final RateCurveService rates =
      new RateCurveService(rateStore, new OptionChainProperties(FALLBACK_RATE));
  private final SimulationService simulations =
      new SimulationService(
          TestSimulations.engine(),
          new InMemorySimulationRepository(),
          TestMarketData.sequentialIds(),
          new SimulationProperties(100, 5040));
  private final Map<String, List<Candle>> storedCandles = new HashMap<>();
  private final List<MarketSnapshot> savedSnapshots = new ArrayList<>();
  private OptionSurfaceProperties surface =
      new OptionSurfaceProperties(null, null, null, null, null);

  private void storeTicker(String symbol, List<Candle> candles) {
    simulations.storeImported(
        TestMarketData.imported(TestMarketData.id(storedCandles.size() + 1L), symbol, candles));
    storedCandles.put(symbol.toUpperCase(), candles);
  }

  private MarketSnapshot store(
      String symbol,
      List<Candle> candles,
      int session,
      double pricingDividend,
      Double snapshotDividend) {
    LocalDate date = candles.get(session).date();
    MarketSnapshot snapshot =
        TestMarketSnapshots.fromProfile(
            symbol,
            candles,
            session,
            TRUE_PROFILE,
            rates.at(date),
            pricingDividend,
            snapshotDividend);
    snapshots.replace(snapshot);
    savedSnapshots.add(snapshot);
    return snapshot;
  }

  private void storeStandardCase() {
    storeTicker("SPY", SPY_CANDLES);
    storeTicker("XLF", XLF_CANDLES);
    storeTicker("IWM", IWM_CANDLES);
    store("SPY", SPY_CANDLES, SESSION, SPY_DIVIDEND, SPY_DIVIDEND);
    store("XLF", XLF_CANDLES, SESSION, 0.0, null);
    store("IWM", IWM_CANDLES, SESSION, 0.0, null);
  }

  private CalibrationService service() {
    return new CalibrationService(snapshots, simulations, rates, surface, CALIBRATION_PROPERTIES);
  }

  private List<CalibrationSample> samples(boolean flatRate, boolean fitSide) {
    return savedSnapshots.stream()
        .filter(snapshot -> FIT_SYMBOLS.contains(snapshot.symbol()) == fitSide)
        .map(snapshot -> sample(snapshot, flatRate))
        .toList();
  }

  private CalibrationSample sample(MarketSnapshot snapshot, boolean flatRate) {
    RateCurve curve = flatRate ? rates.fallback() : rates.at(snapshot.date());
    List<Candle> candles = storedCandles.getOrDefault(snapshot.symbol().toUpperCase(), List.of());
    return new CalibrationSample(snapshot, candles, curve);
  }

  private CalibrationResult expectedResult(boolean flatRate) {
    List<CalibrationSample> all = new ArrayList<>(samples(flatRate, true));
    all.addAll(samples(flatRate, false));
    CalibrationGrid grid =
        new CalibrationGrid(
            GRID.volatilityRiskPremiums(),
            GRID.meanReversionSpeeds(),
            GRID.minSkews(),
            GRID.maxSkews());
    return CALIBRATION.calibrate(all, Set.copyOf(FIT_SYMBOLS), grid, surface.profile());
  }

  private void storeCurveBetweenSnapshots() {
    LocalDate date = SPY_CANDLES.get(SESSION - 5).date();
    rates.importQuotes(RateSeries.IRX, List.of(new RateQuote(date, 42.72)));
    rates.importQuotes(RateSeries.FVX, List.of(new RateQuote(date, 46.73)));
  }

  @Test
  void calibrates_the_stored_snapshots() {
    storeStandardCase();

    CalibrationReport report = service().report();

    assertThat(report.result()).isEqualTo(expectedResult(false));
    assertThat(report.fitSymbols()).containsExactly("SPY", "XLF");
    assertThat(report.result().bestFit().bySymbol()).containsOnlyKeys("SPY", "XLF");
    assertThat(report.result().bestValidation().bySymbol()).containsOnlyKeys("IWM");
  }

  @Test
  void uses_the_curve_of_each_snapshot_date() {
    storeTicker("SPY", SPY_CANDLES);
    storeTicker("XLF", XLF_CANDLES);
    store("SPY", SPY_CANDLES, SESSION - 10, 0.0, null);
    store("XLF", XLF_CANDLES, SESSION - 10, 0.0, null);
    storeCurveBetweenSnapshots();
    store("SPY", SPY_CANDLES, SESSION, 0.0, null);
    store("XLF", XLF_CANDLES, SESSION, 0.0, null);
    LocalDate before = SPY_CANDLES.get(SESSION - 10).date();
    LocalDate after = SPY_CANDLES.get(SESSION).date();

    CalibrationReport report = service().report();

    assertThat(rates.at(before)).isEqualTo(rates.fallback());
    assertThat(rates.at(after)).isNotEqualTo(rates.fallback());
    assertThat(report.result()).isEqualTo(expectedResult(false));
    assertThat(report.result()).isNotEqualTo(expectedResult(true));
  }

  @Test
  void measures_the_flat_rate_effect() {
    storeTicker("SPY", SPY_CANDLES);
    storeTicker("XLF", XLF_CANDLES);
    storeTicker("IWM", IWM_CANDLES);
    storeCurveBetweenSnapshots();
    store("SPY", SPY_CANDLES, SESSION, 0.0, null);
    store("XLF", XLF_CANDLES, SESSION, 0.0, null);
    store("IWM", IWM_CANDLES, SESSION, 0.0, null);

    CalibrationReport report = service().report();

    EquitySurfaceProfile best = report.result().best();
    assertThat(report.fallbackRate()).isEqualTo(FALLBACK_RATE);
    assertThat(report.flatRateFit()).isEqualTo(CALIBRATION.evaluate(samples(true, true), best));
    assertThat(report.flatRateValidation())
        .isEqualTo(CALIBRATION.evaluate(samples(true, false), best));
    assertThat(report.flatRateFit()).isNotEqualTo(report.result().bestFit());
  }

  @Test
  void snapshot_without_candles_is_reported_not_dropped() {
    storeTicker("SPY", SPY_CANDLES);
    storeTicker("XLF", XLF_CANDLES);
    store("SPY", SPY_CANDLES, SESSION, 0.0, null);
    store("XLF", XLF_CANDLES, SESSION, 0.0, null);
    store("AAPL", IWM_CANDLES, SESSION, 0.0, null);

    CalibrationReport report = service().report();

    ComparisonSummary validation = report.result().bestValidation();
    assertThat(validation.snapshots().get(SnapshotStatus.NO_CANDLE_AT_DATE)).isEqualTo(1);
    assertThat(validation.snapshots().get(SnapshotStatus.COMPARED)).isZero();
    assertThat(report.flatRateValidation().snapshots().get(SnapshotStatus.NO_CANDLE_AT_DATE))
        .isEqualTo(1);
  }

  @Test
  void ignores_candles_after_the_snapshot() {
    CalibrationReport withFuture = reportWithFuture(false);
    CalibrationReport truncated = reportWithFuture(true);

    assertThat(withFuture.result().bestFit().snapshots().get(SnapshotStatus.COMPARED)).isEqualTo(2);
    assertThat(withFuture).isEqualTo(truncated);
  }

  private CalibrationReport reportWithFuture(boolean truncate) {
    CalibrationServiceTest fixture = new CalibrationServiceTest();
    fixture.storeTicker(
        "SPY", TestOptionSeries.withDifferentFuture(SPY_CANDLES, SESSION, truncate));
    fixture.storeTicker(
        "XLF", TestOptionSeries.withDifferentFuture(XLF_CANDLES, SESSION, truncate));
    fixture.store("SPY", SPY_CANDLES, SESSION, 0.0, null);
    fixture.store("XLF", XLF_CANDLES, SESSION, 0.0, null);
    return fixture.service().report();
  }

  @Test
  void deterministic() {
    storeStandardCase();
    CalibrationService service = service();

    assertThat(service.report()).isEqualTo(service.report());
  }

  @Test
  void matches_symbols_case_insensitively() {
    storeTicker("SPY", SPY_CANDLES);
    storeTicker("XLF", XLF_CANDLES);
    store("spy", SPY_CANDLES, SESSION, 0.0, null);
    store("XLF", XLF_CANDLES, SESSION, 0.0, null);

    CalibrationReport report = service().report();

    ComparisonSummary baseline = report.result().baselineFit();
    ComparisonSummary validation = report.result().baselineValidation();
    int compared =
        baseline.snapshots().get(SnapshotStatus.COMPARED)
            + validation.snapshots().get(SnapshotStatus.COMPARED);
    int missing =
        baseline.snapshots().get(SnapshotStatus.NO_CANDLE_AT_DATE)
            + validation.snapshots().get(SnapshotStatus.NO_CANDLE_AT_DATE);
    assertThat(compared).isEqualTo(2);
    assertThat(missing).isZero();
  }

  @Test
  void snapshot_dividend_wins_and_profile_dividend_is_the_default() {
    surface = new OptionSurfaceProperties(null, null, null, null, PROFILE_DIVIDEND);
    storeTicker("SPY", SPY_CANDLES);
    storeTicker("XLF", XLF_CANDLES);
    storeTicker("IWM", IWM_CANDLES);
    store("SPY", SPY_CANDLES, SESSION, SPY_DIVIDEND, SPY_DIVIDEND);
    store("XLF", XLF_CANDLES, SESSION, PROFILE_DIVIDEND, null);
    store("IWM", IWM_CANDLES, SESSION, PROFILE_DIVIDEND, null);

    CalibrationReport report = service().report();

    assertThat(report.result()).isEqualTo(expectedResult(false));
    assertThat(report.result().baseline().dividendYield()).isEqualTo(PROFILE_DIVIDEND);
    assertThat(report.result().best().dividendYield()).isEqualTo(PROFILE_DIVIDEND);
    assertThat(report.result().bestFit().snapshotsWithMarketDividend()).isEqualTo(1);
  }
}
