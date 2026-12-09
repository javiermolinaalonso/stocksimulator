package com.simulator;

import static com.simulator.support.TestMarketData.FROM;
import static com.simulator.support.TestMarketData.TO;
import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.backtest.BacktestResult;
import com.simulator.domain.backtest.BacktestSettings;
import com.simulator.domain.model.SimulationResult;
import com.simulator.service.BacktestService;
import com.simulator.service.SimulationService;
import com.simulator.service.TickerImportService;
import com.simulator.support.FakeMarketDataSource;
import com.simulator.support.OfflineMarketData;
import com.simulator.support.TestSimulations;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

// Reinicia la aplicación de verdad: cada contexto se cierra antes de abrir el siguiente sobre el
// mismo fichero.
class RealTickerRestartTest {

  private static final Map<String, String> MA_CROSSOVER =
      Map.of("maType", "SMA", "shortWindow", "2", "longWindow", "3");
  private static final BacktestSettings SETTINGS = new BacktestSettings(10000, 0);
  private static final LocalDate REIMPORT_TO = LocalDate.of(2025, 1, 7);

  @TempDir Path temporary;

  // Argumento de línea de órdenes y no SpringApplicationBuilder.properties(): las propiedades por
  // defecto pierden frente a config/application.yml de test, que pone un fichero aleatorio por
  // contexto y rompería el reinicio.
  private ConfigurableApplicationContext start(Path database) {
    return new SpringApplicationBuilder(SimulatorApplication.class, OfflineMarketData.class)
        .web(WebApplicationType.NONE)
        .run("--simulator.database.file=" + database);
  }

  private static BacktestResult backtest(ConfigurableApplicationContext context, UUID id) {
    return context
        .getBean(BacktestService.class)
        .run(id, 0, "ma-crossover", MA_CROSSOVER, SETTINGS);
  }

  private static List<SimulationResult> watchlist(ConfigurableApplicationContext context) {
    return context.getBean(SimulationService.class).findAll();
  }

  @Test
  void real_tickers_survive_restarts_and_reimports_keep_their_place() {
    Path database = temporary.resolve("anidado").resolve("simulator.db");
    assertThat(database.getParent()).doesNotExist();

    SimulationResult apple;
    SimulationResult microsoft;
    BacktestResult firstBacktest;
    try (ConfigurableApplicationContext context = start(database)) {
      TickerImportService imports = context.getBean(TickerImportService.class);
      apple = imports.importTicker("AAPL", FROM, TO);
      microsoft = imports.importTicker("MSFT", FROM, TO);
      context.getBean(SimulationService.class).simulate(TestSimulations.config(1, 5));
      firstBacktest = backtest(context, apple.id());
    }
    assertThat(database).isRegularFile();

    SimulationResult reimported;
    try (ConfigurableApplicationContext context = start(database)) {
      List<SimulationResult> restored = watchlist(context);
      assertThat(restored).as("CA-3: same real tickers in order").containsExactly(microsoft, apple);
      assertThat(restored)
          .as("CA-5: simulated assets are not persisted")
          .noneMatch(result -> result.config().ticker().equals("ACME"));
      assertThat(backtest(context, apple.id()))
          .as("CA-3: identical backtest")
          .isEqualTo(firstBacktest);
      assertThat(context.getBean(FakeMarketDataSource.class).totalCalls())
          .as("CA-3: the source is not called again")
          .isZero();

      reimported =
          context.getBean(TickerImportService.class).importTicker("AAPL", FROM, REIMPORT_TO);
    }
    assertThat(reimported.id()).as("CA-4: reimport reuses the id").isEqualTo(apple.id());

    try (ConfigurableApplicationContext context = start(database)) {
      List<SimulationResult> restored = watchlist(context);
      assertThat(restored)
          .as("CA-4: replaced copy keeps its place")
          .containsExactly(microsoft, reimported);
      assertThat(restored.getLast().paths().getFirst().candles()).hasSize(3);
    }
  }
}
