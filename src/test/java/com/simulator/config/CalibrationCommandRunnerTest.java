package com.simulator.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.calibration.MarketOptionQuote;
import com.simulator.domain.calibration.MarketSnapshot;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.option.EquitySurfaceProfile;
import com.simulator.domain.rates.RateCurve;
import com.simulator.domain.rates.RatePoint;
import com.simulator.domain.rates.RateSeries;
import com.simulator.persistence.InMemorySimulationRepository;
import com.simulator.persistence.WatchlistRepository;
import com.simulator.persistence.marketfiles.MarketFileReader;
import com.simulator.persistence.sqlite.SqliteMarketSnapshotStore;
import com.simulator.persistence.sqlite.SqliteRateCurveStore;
import com.simulator.service.CalibrationReportFormatter;
import com.simulator.service.CalibrationService;
import com.simulator.service.IdGenerator;
import com.simulator.service.MarketDataImportService;
import com.simulator.service.RateCurveService;
import com.simulator.service.SimulationService;
import com.simulator.service.properties.CalibrationProperties;
import com.simulator.service.properties.OptionChainProperties;
import com.simulator.service.properties.OptionSurfaceProperties;
import com.simulator.service.properties.SimulationProperties;
import com.simulator.support.TestDatabase;
import com.simulator.support.TestMarketData;
import com.simulator.support.TestMarketSnapshots;
import com.simulator.support.TestOptionSeries;
import com.simulator.support.TestSimulations;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.DefaultApplicationArguments;

@Timeout(value = 120, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class CalibrationCommandRunnerTest {

  private static final int SESSION = 300;
  private static final int EARLIER_SESSION = 290;
  private static final int RETURNS = 350;
  private static final double SPY_DIVIDEND = 0.0125;
  private static final String SPY_DIVIDEND_CELL = "1.25";
  private static final LocalDate IRX_DATE = LocalDate.of(2026, 12, 15);
  private static final double IRX_RATE = 0.04354889381879181833;
  private static final EquitySurfaceProfile TRUE_PROFILE =
      new EquitySurfaceProfile(0.03, 3.0, 0.10, 0.45, 0.0);
  private static final RateCurve CURVE = RateCurve.flat(0.04);
  private static final String OPTION_HEADER =
      "symbol,date,spot,dividend_yield,type,strike,expiry,bid,ask";

  private static final List<Candle> SPY_CANDLES =
      TestOptionSeries.asymmetric(0.008, 0.012, RETURNS);
  private static final List<Candle> XLF_CANDLES =
      TestOptionSeries.constantMagnitude(0.18, RETURNS, 11L);
  private static final List<Candle> IWM_CANDLES =
      TestOptionSeries.constantMagnitude(0.25, RETURNS, 13L);

  private static final CalibrationProperties PROPERTIES =
      new CalibrationProperties(
          List.of("SPY", "XLF"),
          0.25,
          new CalibrationProperties.Grid(
              List.of(0.02, 0.03), List.of(3.0, 5.0), List.of(0.0, 0.1), List.of(0.30, 0.45)));

  @TempDir Path directory;

  private TestDatabase database;
  private SqliteRateCurveStore rateStore;
  private SqliteMarketSnapshotStore snapshotStore;
  private WatchlistRepository watchlist;
  private CalibrationCommandRunner runner;
  private Path market;

  private MarketSnapshot spyEarlier;
  private MarketSnapshot spyLatest;
  private MarketSnapshot xlf;
  private MarketSnapshot iwm;

  @BeforeEach
  void setUp() throws IOException {
    database = TestDatabase.open(directory);
    rateStore = new SqliteRateCurveStore(database.jdbc(), database.transactions());
    snapshotStore = new SqliteMarketSnapshotStore(database.jdbc(), database.transactions());
    watchlist = new WatchlistRepository(new InMemorySimulationRepository(), database.store());
    IdGenerator ids = TestMarketData.sequentialIds();
    SimulationService simulations =
        new SimulationService(
            TestSimulations.engine(), watchlist, ids, new SimulationProperties(100, 5040));
    RateCurveService rates = new RateCurveService(rateStore, new OptionChainProperties(0.04));
    runner =
        new CalibrationCommandRunner(
            new MarketFileReader(),
            rates,
            new MarketDataImportService(snapshotStore, simulations, ids),
            new CalibrationService(
                snapshotStore,
                simulations,
                rates,
                new OptionSurfaceProperties(null, null, null, null, null),
                PROPERTIES),
            new CalibrationReportFormatter());

    spyEarlier = snapshot("SPY", SPY_CANDLES, EARLIER_SESSION, null);
    spyLatest = snapshot("SPY", SPY_CANDLES, SESSION, SPY_DIVIDEND);
    xlf = snapshot("XLF", XLF_CANDLES, SESSION, null);
    iwm = snapshot("IWM", IWM_CANDLES, SESSION, null);
    market = directory.resolve("market");
    writeMarket();
  }

  private static MarketSnapshot snapshot(
      String symbol, List<Candle> candles, int session, Double dividend) {
    return TestMarketSnapshots.fromProfile(
        symbol, candles, session, TRUE_PROFILE, CURVE, dividend == null ? 0.0 : dividend, dividend);
  }

  private void writeMarket() throws IOException {
    write("rates/IRX.csv", List.of("date,close", IRX_DATE + ",42.72"));
    writeCandles("SPY", SPY_CANDLES);
    writeCandles("XLF", XLF_CANDLES);
    writeCandles("IWM", IWM_CANDLES);
    List<String> spy = withHeader(optionRows(spyEarlier, ""));
    spy.addAll(optionRows(spyLatest, SPY_DIVIDEND_CELL));
    write("options/SPY.csv", spy);
    write("options/XLF.csv", withHeader(optionRows(xlf, "")));
    write("options/IWM.csv", withHeader(optionRows(iwm, "")));
  }

  private static List<String> withHeader(List<String> rows) {
    List<String> lines = new ArrayList<>(List.of(OPTION_HEADER));
    lines.addAll(rows);
    return lines;
  }

  private static List<String> optionRows(MarketSnapshot snapshot, String dividendCell) {
    List<String> rows = new ArrayList<>();
    for (MarketOptionQuote quote : snapshot.contracts()) {
      rows.add(
          String.join(
              ",",
              snapshot.symbol(),
              snapshot.date().toString(),
              Double.toString(snapshot.spot()),
              dividendCell,
              quote.type().name(),
              Double.toString(quote.strike()),
              quote.expiry().toString(),
              Double.toString(quote.bid()),
              Double.toString(quote.ask())));
    }
    return rows;
  }

  private void writeCandles(String symbol, List<Candle> candles) throws IOException {
    List<String> lines = new ArrayList<>(List.of("date,open,high,low,close,volume"));
    for (Candle c : candles) {
      lines.add(
          String.join(
              ",",
              c.date().toString(),
              Double.toString(c.open()),
              Double.toString(c.high()),
              Double.toString(c.low()),
              Double.toString(c.close()),
              Long.toString(c.volume())));
    }
    write("candles/" + symbol + ".csv", lines);
  }

  private void write(String relative, List<String> lines) throws IOException {
    Path file = market.resolve(relative);
    Files.createDirectories(file.getParent());
    Files.write(file, lines, StandardCharsets.UTF_8);
  }

  private static ApplicationArguments args(String... values) {
    return new DefaultApplicationArguments(values);
  }

  private void importMarket() throws Exception {
    runner.run(args("calibration", "import", market.toString()));
  }

  private long storedRows() {
    return database.countRows("rate_curve_point")
        + database.countRows("option_snapshot")
        + database.countRows("option_snapshot_contract")
        + watchlist.findAll().size();
  }

  private MarketSnapshot stored(String symbol, LocalDate date) {
    return snapshotStore.findAll().stream()
        .filter(s -> s.symbol().equals(symbol) && s.date().equals(date))
        .findFirst()
        .orElseThrow();
  }

  @Test
  void import_loads_rates_candles_and_snapshots() throws Exception {
    importMarket();

    List<RatePoint> points = rateStore.findAll();
    assertThat(points).hasSize(1);
    assertThat(points.getFirst().series()).isEqualTo(RateSeries.IRX);
    assertThat(points.getFirst().date()).isEqualTo(IRX_DATE);
    assertThat(points.getFirst().rate()).isCloseTo(IRX_RATE, within(1e-15));

    List<SimulationResult> tickers = watchlist.findAll();
    assertThat(tickers)
        .extracting(result -> result.config().ticker())
        .containsExactlyInAnyOrder("SPY", "XLF", "IWM");
    SimulationResult spy =
        tickers.stream().filter(r -> r.config().ticker().equals("SPY")).findFirst().orElseThrow();
    assertThat(spy.paths().getFirst().candles()).isEqualTo(SPY_CANDLES);

    assertThat(snapshotStore.findAll()).containsExactlyInAnyOrder(spyEarlier, spyLatest, xlf, iwm);
  }

  @Test
  void import_reads_the_market_dividend_as_a_fraction_or_null() throws Exception {
    importMarket();

    assertThat(stored("SPY", spyLatest.date()).dividendYield()).isEqualTo(SPY_DIVIDEND);
    assertThat(stored("SPY", spyEarlier.date()).dividendYield()).isNull();
  }

  @Test
  void report_writes_the_markdown_file() throws Exception {
    importMarket();
    Path out = directory.resolve("out/iv.md");

    runner.run(args("calibration", "report", out.toString()));

    assertThat(out.getParent()).isDirectory();
    String markdown = Files.readString(out, StandardCharsets.UTF_8);
    assertThat(markdown)
        .contains("## Contratos excluidos")
        .contains("### SPY (ajuste)")
        .contains("### XLF (ajuste)")
        .contains("### IWM (validación)");
  }

  @Test
  void report_is_byte_identical_twice() throws Exception {
    importMarket();
    Path first = directory.resolve("out/first.md");
    Path second = directory.resolve("out/second.md");

    runner.run(args("calibration", "report", first.toString()));
    runner.run(args("calibration", "report", second.toString()));

    assertThat(Files.readAllBytes(first)).isNotEmpty().isEqualTo(Files.readAllBytes(second));
  }

  @Test
  void without_calibration_arguments_does_nothing() throws Exception {
    runner.run(args());
    runner.run(args("--server.port=0"));
    runner.run(args("--server.port=0", "other", "import", market.toString()));

    assertThat(storedRows()).isZero();
  }

  @Test
  void wrong_usage_fails_with_a_clear_message() {
    String[][] wrongUsages = {
      {"calibration"},
      {"calibration", "foo", "x"},
      {"calibration", "import"},
      {"calibration", "report"}
    };
    for (String[] wrong : wrongUsages) {
      assertThatThrownBy(() -> runner.run(args(wrong)))
          .as(String.join(" ", wrong))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("calibration import")
          .hasMessageContaining("calibration report");
    }
    assertThat(storedRows()).isZero();
  }

  @Test
  void import_of_a_missing_directory_fails() {
    Path missing = directory.resolve("nothing-here");

    assertThatThrownBy(() -> runner.run(args("calibration", "import", missing.toString())))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("nothing-here");
    assertThat(storedRows()).isZero();
  }
}
