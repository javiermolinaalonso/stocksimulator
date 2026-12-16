package com.simulator.persistence.marketfiles;

import com.simulator.domain.calibration.MarketOptionQuote;
import com.simulator.domain.calibration.MarketSnapshot;
import com.simulator.domain.model.Candle;
import com.simulator.domain.option.OptionType;
import com.simulator.domain.rates.RateQuote;
import com.simulator.domain.rates.RateSeries;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Stream;

public final class MarketFileReader {

  private static final String RATE_HEADER = "date,close";
  private static final String CANDLE_HEADER = "date,open,high,low,close,volume";
  private static final String OPTION_HEADER =
      "symbol,date,spot,dividend_yield,type,strike,expiry,bid,ask";
  private static final double PERCENT = 100.0;

  public MarketFiles read(Path directory) {
    if (!Files.isDirectory(directory)) {
      throw new IllegalArgumentException("Market data directory not found: " + directory);
    }
    Map<RateSeries, List<RateQuote>> rates = new EnumMap<>(RateSeries.class);
    for (Path file : csvFiles(directory.resolve("rates"))) {
      RateSeries series = series(file);
      List<RateQuote> quotes =
          new ArrayList<>(rows(file, RATE_HEADER, r -> new RateQuote(date(r[0]), num(r[1]))));
      quotes.sort(Comparator.comparing(RateQuote::date));
      rates.put(series, List.copyOf(quotes));
    }
    TreeMap<String, List<Candle>> candles = new TreeMap<>();
    for (Path file : csvFiles(directory.resolve("candles"))) {
      candles.put(baseName(file), rows(file, CANDLE_HEADER, MarketFileReader::candle));
    }
    return new MarketFiles(rates, candles, snapshots(csvFiles(directory.resolve("options"))));
  }

  private static Candle candle(String[] r) {
    return new Candle(date(r[0]), num(r[1]), num(r[2]), num(r[3]), num(r[4]), Long.parseLong(r[5]));
  }

  private static RateSeries series(Path file) {
    try {
      return RateSeries.valueOf(baseName(file));
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("Unknown rate series in " + file.getFileName(), e);
    }
  }

  private static List<MarketSnapshot> snapshots(List<Path> files) {
    Map<SnapshotKey, SnapshotBuilder> groups = new TreeMap<>();
    for (Path file : files) {
      rows(
          file,
          OPTION_HEADER,
          r -> {
            SnapshotKey key = new SnapshotKey(r[0], date(r[1]));
            double spot = num(r[2]);
            Double dividend = r[3].isBlank() ? null : num(r[3]) / PERCENT;
            if (dividend != null && dividend < 0) {
              throw new IllegalArgumentException("dividend_yield must not be negative");
            }
            SnapshotBuilder group =
                groups.computeIfAbsent(key, k -> new SnapshotBuilder(spot, dividend));
            group.check(key, spot, dividend);
            group.contracts.add(
                new MarketOptionQuote(
                    OptionType.valueOf(r[4]), num(r[5]), date(r[6]), num(r[7]), num(r[8])));
            return key;
          });
    }
    return groups.entrySet().stream()
        .map(e ->
            new MarketSnapshot(
                e.getKey().symbol(),
                e.getKey().date(),
                e.getValue().spot,
                e.getValue().dividend,
                e.getValue().contracts))
        .toList();
  }

  private static <T> List<T> rows(Path file, String header, Function<String[], T> parser) {
    List<String> lines;
    try {
      lines = Files.readAllLines(file, StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    if (lines.isEmpty() || !lines.get(0).equals(header)) {
      throw new IllegalArgumentException(location(file, 1) + ": expected header " + header);
    }
    int columns = header.split(",").length;
    List<T> result = new ArrayList<>();
    for (int i = 1; i < lines.size(); i++) {
      if (lines.get(i).isBlank()) {
        continue;
      }
      String[] fields = lines.get(i).split(",", -1);
      if (fields.length != columns) {
        throw new IllegalArgumentException(
            location(file, i + 1) + ": expected " + columns + " columns but got " + fields.length);
      }
      try {
        result.add(parser.apply(fields));
      } catch (RuntimeException e) {
        throw new IllegalArgumentException(location(file, i + 1) + ": " + e.getMessage(), e);
      }
    }
    return result;
  }

  private static List<Path> csvFiles(Path directory) {
    if (!Files.isDirectory(directory)) {
      return List.of();
    }
    try (Stream<Path> list = Files.list(directory)) {
      return list.filter(p -> p.getFileName().toString().endsWith(".csv"))
          .filter(Files::isRegularFile)
          .sorted(Comparator.comparing(p -> p.getFileName().toString()))
          .toList();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String location(Path file, int line) {
    return file.getFileName() + " line " + line;
  }

  private static String baseName(Path file) {
    String name = file.getFileName().toString();
    return name.substring(0, name.length() - ".csv".length());
  }

  private static LocalDate date(String value) {
    return LocalDate.parse(value);
  }

  private static double num(String value) {
    return Double.parseDouble(value);
  }

  private record SnapshotKey(String symbol, LocalDate date) implements Comparable<SnapshotKey> {
    private static final Comparator<SnapshotKey> ORDER =
        Comparator.comparing(SnapshotKey::symbol).thenComparing(SnapshotKey::date);

    @Override
    public int compareTo(SnapshotKey other) {
      return ORDER.compare(this, other);
    }
  }

  private static final class SnapshotBuilder {
    private final double spot;
    private final Double dividend;
    private final List<MarketOptionQuote> contracts = new ArrayList<>();

    private SnapshotBuilder(double spot, Double dividend) {
      this.spot = spot;
      this.dividend = dividend;
    }

    private void check(SnapshotKey key, double otherSpot, Double otherDividend) {
      if (spot != otherSpot || !Objects.equals(dividend, otherDividend)) {
        throw new IllegalArgumentException(
            "inconsistent spot or dividend_yield for " + key.symbol() + " " + key.date());
      }
    }
  }
}
