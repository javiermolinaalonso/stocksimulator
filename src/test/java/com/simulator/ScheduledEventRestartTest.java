package com.simulator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.event.BaseEventCalendar;
import com.simulator.domain.event.EventCalendar;
import com.simulator.domain.event.ScheduledEvent;
import com.simulator.domain.event.ScheduledEventType;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.option.OptionChain;
import com.simulator.domain.option.OptionChains;
import com.simulator.domain.rates.RateCurve;
import com.simulator.service.OptionChainService;
import com.simulator.service.ScheduledEventService;
import com.simulator.service.SimulationService;
import com.simulator.service.exceptions.SimulationNotFoundException;
import com.simulator.service.properties.OptionChainProperties;
import com.simulator.support.OfflineMarketData;
import com.simulator.support.TestDatabase;
import com.simulator.support.TestMarketData;
import com.simulator.support.TestOptionSeries;
import com.simulator.support.TestSimulations;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

// Reinicia la aplicación de verdad sobre una base temporal: cada contexto se cierra antes de abrir
// el siguiente sobre el mismo fichero.
class ScheduledEventRestartTest {

  private static final int SESSION_INDEX = 300;
  private static final int SERIES_SESSIONS = 400;
  private static final long SERIES_SEED = 7;
  private static final double MOVE = 0.0321;

  @TempDir Path temporary;

  // Argumento de línea de órdenes y no SpringApplicationBuilder.properties(): las propiedades por
  // defecto pierden frente a config/application.yml de test, que pone un fichero aleatorio por
  // contexto y rompería el reinicio.
  private ConfigurableApplicationContext start() {
    return new SpringApplicationBuilder(SimulatorApplication.class, OfflineMarketData.class)
        .web(WebApplicationType.NONE)
        .run("--simulator.database.file=" + temporary.resolve(TestDatabase.FILE_NAME));
  }

  private static LocalDate session(SimulationResult asset, int index) {
    return asset.paths().getFirst().candles().get(index).date();
  }

  private static OptionChain served(
      ConfigurableApplicationContext context, SimulationResult asset) {
    return context
        .getBean(OptionChainService.class)
        .chain(asset.id(), 0, session(asset, SESSION_INDEX))
        .chain();
  }

  private static OptionChain withoutEvents(
      ConfigurableApplicationContext context, SimulationResult asset) {
    return context
        .getBean(OptionChains.class)
        .at(
            asset.id(),
            asset.paths().getFirst(),
            SESSION_INDEX,
            RateCurve.flat(context.getBean(OptionChainProperties.class).riskFreeRate()),
            List.of());
  }

  @Test
  void events_of_real_tickers_survive_restarts() {
    SimulationResult apple;
    ScheduledEvent event;
    try (ConfigurableApplicationContext context = start()) {
      apple =
          context
              .getBean(SimulationService.class)
              .storeImported(
                  TestMarketData.imported(
                      TestMarketData.id(500),
                      "AAPL",
                      TestOptionSeries.constantMagnitude(0.30, SERIES_SESSIONS, SERIES_SEED)));
      event =
          context
              .getBean(ScheduledEventService.class)
              .add(
                  apple.id(),
                  session(apple, SESSION_INDEX).plusDays(3),
                  ScheduledEventType.MACRO,
                  MOVE);
    }

    try (ConfigurableApplicationContext context = start()) {
      assertThat(context.getBean(ScheduledEventService.class).calendar(apple.id()))
          .isEqualTo(new EventCalendar(List.of(event)));
      assertThat(served(context, apple)).isNotEqualTo(withoutEvents(context, apple));
    }
  }

  @Test
  void simulated_assets_and_their_edits_do_not_survive() {
    SimulationResult stock;
    try (ConfigurableApplicationContext context = start()) {
      stock = context.getBean(SimulationService.class).simulate(TestSimulations.config(1, 5));
      context
          .getBean(ScheduledEventService.class)
          .add(stock.id(), session(stock, 1), ScheduledEventType.NEWS, MOVE);
    }

    try (ConfigurableApplicationContext context = start()) {
      assertThatThrownBy(() -> context.getBean(SimulationService.class).findById(stock.id()))
          .isInstanceOf(SimulationNotFoundException.class);
    }
    assertThat(TestDatabase.open(temporary).countRows("scheduled_event")).isZero();
  }

  @Test
  void base_calendar_of_a_simulated_stock_is_recomputed_identically_after_restart() {
    SimulationResult stock;
    EventCalendar before;
    try (ConfigurableApplicationContext context = start()) {
      stock =
          context
              .getBean(SimulationService.class)
              .simulate(
                  TestSimulations.config(
                      1, 200, TestSimulations.gbm(0.08, 0.25).withAssetProfile("large-cap")));
      before = context.getBean(BaseEventCalendar.class).of(stock);
    }

    assertThat(before.events()).isNotEmpty();
    try (ConfigurableApplicationContext context = start()) {
      assertThat(context.getBean(BaseEventCalendar.class).of(stock)).isEqualTo(before);
    }
  }
}
