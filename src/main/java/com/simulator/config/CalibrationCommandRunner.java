package com.simulator.config;

import com.simulator.persistence.marketfiles.MarketFileReader;
import com.simulator.persistence.marketfiles.MarketFiles;
import com.simulator.service.CalibrationReportFormatter;
import com.simulator.service.CalibrationService;
import com.simulator.service.MarketDataImportService;
import com.simulator.service.RateCurveService;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

public class CalibrationCommandRunner implements ApplicationRunner {

  private static final String COMMAND = "calibration";
  private static final String USAGE =
      "Usage: calibration import <market-directory> | calibration report <output-file>";

  private final MarketFileReader reader;
  private final RateCurveService rates;
  private final MarketDataImportService imports;
  private final CalibrationService calibration;
  private final CalibrationReportFormatter formatter;

  public CalibrationCommandRunner(
      MarketFileReader reader,
      RateCurveService rates,
      MarketDataImportService imports,
      CalibrationService calibration,
      CalibrationReportFormatter formatter) {
    this.reader = reader;
    this.rates = rates;
    this.imports = imports;
    this.calibration = calibration;
    this.formatter = formatter;
  }

  @Override
  public void run(ApplicationArguments args) {
    List<String> words = args.getNonOptionArgs();
    if (words.isEmpty() || !COMMAND.equals(words.getFirst())) {
      return;
    }
    if (words.size() != 3) {
      throw new IllegalArgumentException(USAGE);
    }
    Path path = Path.of(words.get(2));
    switch (words.get(1)) {
      case "import" -> importMarket(path);
      case "report" -> writeReport(path);
      default -> throw new IllegalArgumentException(USAGE);
    }
  }

  private void importMarket(Path directory) {
    MarketFiles files = reader.read(directory);
    files.rates().forEach(rates::importQuotes);
    files.candles().forEach(imports::importCandles);
    imports.importSnapshots(files.snapshots());
  }

  private void writeReport(Path file) {
    String markdown = formatter.format(calibration.report());
    try {
      Files.createDirectories(file.toAbsolutePath().getParent());
      Files.writeString(file, markdown, StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
