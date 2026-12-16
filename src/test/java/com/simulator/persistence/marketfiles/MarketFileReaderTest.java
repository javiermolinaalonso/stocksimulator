package com.simulator.persistence.marketfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.calibration.MarketOptionQuote;
import com.simulator.domain.calibration.MarketSnapshot;
import com.simulator.domain.model.Candle;
import com.simulator.domain.option.OptionType;
import com.simulator.domain.rates.RateQuote;
import com.simulator.domain.rates.RateSeries;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MarketFileReaderTest {

  private static final String RATE_HEADER = "date,close";
  private static final String CANDLE_HEADER = "date,open,high,low,close,volume";
  private static final String OPTION_HEADER =
      "symbol,date,spot,dividend_yield,type,strike,expiry,bid,ask";
  private static final LocalDate DAY = LocalDate.parse("2026-12-16");
  private static final LocalDate EXPIRY = LocalDate.parse("2026-12-18");

  @TempDir Path root;

  private final MarketFileReader reader = new MarketFileReader();

  private Path write(String relative, String... lines) throws IOException {
    Path file = root.resolve(relative);
    Files.createDirectories(file.getParent());
    Files.write(file, List.of(lines));
    return file;
  }

  private static String option(
      String symbol, String spot, String dividend, String type, String strike) {
    return String.join(
        ",", symbol, "2026-12-16", spot, dividend, type, strike, "2026-12-18", "8.20", "8.42");
  }

  private static MarketSnapshot snapshot(MarketFiles files, String symbol) {
    return files.snapshots().stream()
        .filter(s -> s.symbol().equals(symbol))
        .findFirst()
        .orElseThrow();
  }

  @Test
  void reads_rate_quotes_by_series() throws IOException {
    write("rates/IRX.csv", RATE_HEADER, "2026-12-15,42.72", "", "2026-12-14,42.50");

    MarketFiles files = reader.read(root);

    assertThat(files.rates().get(RateSeries.IRX))
        .containsExactly(
            new RateQuote(LocalDate.parse("2026-12-14"), 42.50),
            new RateQuote(LocalDate.parse("2026-12-15"), 42.72));
  }

  @Test
  void unknown_rate_series_fails() throws IOException {
    write("rates/TNX.csv", RATE_HEADER, "2026-12-15,42.72");

    assertThatThrownBy(() -> reader.read(root))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("TNX.csv");
  }

  @Test
  void reads_candles_by_symbol() throws IOException {
    write("candles/SPY.csv", CANDLE_HEADER, "2026-12-15,680.0,685.5,678.25,684.0,1234567");

    MarketFiles files = reader.read(root);

    assertThat(files.candles().get("SPY"))
        .containsExactly(
            new Candle(LocalDate.parse("2026-12-15"), 680.0, 685.5, 678.25, 684.0, 1234567L));
  }

  @Test
  void invalid_candle_fails_with_file_and_line() throws IOException {
    write(
        "candles/SPY.csv",
        CANDLE_HEADER,
        "2026-12-14,680.0,685.5,678.25,684.0,100",
        "2026-12-15,680.0,685.5,681.0,684.0,100");

    assertThatThrownBy(() -> reader.read(root))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("SPY.csv")
        .hasMessageContaining("3");
  }

  @Test
  void groups_option_rows_into_snapshots() throws IOException {
    write(
        "options/all.csv",
        OPTION_HEADER,
        option("SPY", "681.50", "1.25", "PUT", "690"),
        option("SPY", "681.50", "1.25", "CALL", "690"),
        option("XLF", "50.10", "1.50", "CALL", "50"));

    MarketFiles files = reader.read(root);

    assertThat(files.snapshots()).hasSize(2);
    MarketSnapshot spy = snapshot(files, "SPY");
    assertThat(spy.date()).isEqualTo(DAY);
    assertThat(spy.spot()).isEqualTo(681.50);
    assertThat(spy.contracts())
        .containsExactlyInAnyOrder(
            new MarketOptionQuote(OptionType.PUT, 690, EXPIRY, 8.20, 8.42),
            new MarketOptionQuote(OptionType.CALL, 690, EXPIRY, 8.20, 8.42));
    MarketSnapshot xlf = snapshot(files, "XLF");
    assertThat(xlf.spot()).isEqualTo(50.10);
    assertThat(xlf.contracts()).hasSize(1);
  }

  @Test
  void snapshot_rows_spread_over_files_are_merged() throws IOException {
    write("options/a.csv", OPTION_HEADER, option("SPY", "681.50", "1.25", "PUT", "690"));
    write("options/b.csv", OPTION_HEADER, option("SPY", "681.50", "1.25", "CALL", "690"));

    MarketFiles files = reader.read(root);

    assertThat(files.snapshots()).hasSize(1);
    assertThat(files.snapshots().get(0).contracts()).hasSize(2);
  }

  @Test
  void inconsistent_spot_fails() throws IOException {
    write(
        "options/a.csv",
        OPTION_HEADER,
        option("SPY", "681.50", "1.25", "PUT", "690"),
        option("SPY", "682.00", "1.25", "CALL", "690"));

    assertThatThrownBy(() -> reader.read(root)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void reads_dividend_yield_as_a_fraction() throws IOException {
    write(
        "options/a.csv",
        OPTION_HEADER,
        option("SPY", "681.50", "1.25", "PUT", "690"),
        option("XLF", "50.10", "0", "PUT", "50"),
        option("QQQ", "500.00", "", "PUT", "500"));

    MarketFiles files = reader.read(root);

    assertThat(snapshot(files, "SPY").dividendYield()).isCloseTo(0.0125, within(1e-15));
    assertThat(snapshot(files, "XLF").dividendYield()).isEqualTo(0.0);
    assertThat(snapshot(files, "QQQ").dividendYield()).isNull();
  }

  @Test
  void inconsistent_dividend_fails() throws IOException {
    write(
        "options/a.csv",
        OPTION_HEADER,
        option("SPY", "681.50", "1.25", "PUT", "690"),
        option("SPY", "681.50", "", "CALL", "690"));
    assertThatThrownBy(() -> reader.read(root)).isInstanceOf(IllegalArgumentException.class);

    write(
        "options/a.csv",
        OPTION_HEADER,
        option("SPY", "681.50", "1.25", "PUT", "690"),
        option("SPY", "681.50", "1.30", "CALL", "690"));
    assertThatThrownBy(() -> reader.read(root)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void negative_dividend_fails() throws IOException {
    write("options/a.csv", OPTION_HEADER, option("SPY", "681.50", "-0.5", "PUT", "690"));

    assertThatThrownBy(() -> reader.read(root))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("a.csv")
        .hasMessageContaining("2");
  }

  @Test
  void wrong_header_fails() throws IOException {
    write("rates/IRX.csv", "date,price", "2026-12-15,42.72");

    assertThatThrownBy(() -> reader.read(root))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("IRX.csv")
        .hasMessageContaining("1");
  }

  @Test
  void wrong_column_count_fails() throws IOException {
    write("rates/IRX.csv", RATE_HEADER, "2026-12-14,42.50", "2026-12-15,42.72,9");

    assertThatThrownBy(() -> reader.read(root))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("IRX.csv")
        .hasMessageContaining("3");
  }

  @Test
  void non_numeric_value_fails() throws IOException {
    write("rates/IRX.csv", RATE_HEADER, "2026-12-15,abc");

    assertThatThrownBy(() -> reader.read(root))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("IRX.csv")
        .hasMessageContaining("2");
  }

  @Test
  void missing_directories_are_empty() {
    MarketFiles files = reader.read(root);

    assertThat(files.rates()).isEmpty();
    assertThat(files.candles()).isEmpty();
    assertThat(files.snapshots()).isEmpty();
  }

  @Test
  void output_does_not_depend_on_file_listing_order(@TempDir Path other) throws IOException {
    String[] names = {"a", "b", "c"};
    String[] symbols = {"SPY", "XLF", "QQQ"};
    for (int i = 0; i < names.length; i++) {
      write(
          "options/" + names[i] + ".csv",
          OPTION_HEADER,
          option(symbols[i], "100.00", "1.00", "CALL", "100"));
      write("candles/" + symbols[i] + ".csv", CANDLE_HEADER, "2026-12-15,1,2,1,2,10");
    }
    write("rates/FVX.csv", RATE_HEADER, "2026-12-15,400");
    write("rates/IRX.csv", RATE_HEADER, "2026-12-15,42.72");
    Files.createDirectories(other.resolve("options"));
    Files.createDirectories(other.resolve("candles"));
    Files.createDirectories(other.resolve("rates"));
    for (int i = names.length - 1; i >= 0; i--) {
      Files.copy(
          root.resolve("options/" + names[i] + ".csv"),
          other.resolve("options/" + names[i] + ".csv"));
      Files.copy(
          root.resolve("candles/" + symbols[i] + ".csv"),
          other.resolve("candles/" + symbols[i] + ".csv"));
    }
    Files.copy(root.resolve("rates/IRX.csv"), other.resolve("rates/IRX.csv"));
    Files.copy(root.resolve("rates/FVX.csv"), other.resolve("rates/FVX.csv"));

    MarketFiles first = reader.read(root);
    MarketFiles second = reader.read(other);

    assertThat(first).isEqualTo(second);
    assertThat(first.rates()).isInstanceOf(EnumMap.class);
    assertThat(first.rates().keySet()).containsExactly(RateSeries.IRX, RateSeries.FVX);
    assertThat(first.candles()).isInstanceOf(TreeMap.class);
    assertThat(first.candles().keySet()).containsExactly("QQQ", "SPY", "XLF");
    assertThat(first.snapshots())
        .extracting(MarketSnapshot::symbol)
        .containsExactly("QQQ", "SPY", "XLF");
  }

  @Test
  void missing_root_directory_fails() {
    assertThatThrownBy(() -> reader.read(root.resolve("absent")))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
