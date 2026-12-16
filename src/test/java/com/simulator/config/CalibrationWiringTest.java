package com.simulator.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.port.MarketSnapshotRepository;
import com.simulator.persistence.marketfiles.MarketFileReader;
import com.simulator.persistence.sqlite.SqliteMarketSnapshotStore;
import com.simulator.service.CalibrationReportFormatter;
import com.simulator.service.CalibrationService;
import com.simulator.service.MarketDataImportService;
import com.simulator.service.properties.CalibrationProperties;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

// Base propia: este contexto no debe compartir datos con los de otros tests.
@SpringBootTest(
    properties = "simulator.database.file=target/test-data/calibration-wiring-${random.uuid}.db")
class CalibrationWiringTest {

  @Autowired private ApplicationContext context;
  @Autowired private MarketSnapshotRepository snapshots;
  @Autowired private CalibrationProperties properties;
  @Autowired private JdbcClient jdbc;

  @Test
  void publishes_the_calibration_beans() {
    var factory = ((ConfigurableApplicationContext) context).getBeanFactory();

    assertThat(snapshots).isInstanceOf(SqliteMarketSnapshotStore.class);
    List<Class<?>> types =
        List.of(
            MarketSnapshotRepository.class,
            MarketDataImportService.class,
            CalibrationService.class,
            CalibrationReportFormatter.class,
            MarketFileReader.class,
            CalibrationCommandRunner.class);
    for (Class<?> type : types) {
      String[] names = context.getBeanNamesForType(type);
      assertThat(names).as(type.getSimpleName()).hasSize(1);
      assertThat(factory.getBeanDefinition(names[0]).getFactoryBeanName())
          .as(type.getSimpleName())
          .isEqualTo("calibrationWiring");
    }
    assertThat(properties).isEqualTo(new CalibrationProperties(null, null, null));
    assertThat(properties.fitSymbols()).containsExactly("SPY", "XLF");
    assertThat(properties.maxRelativeSpread()).isEqualTo(0.25);
  }

  @Test
  void context_starts_without_running_the_command() {
    assertThat(jdbc.sql("SELECT COUNT(*) FROM option_snapshot").query(Long.class).single())
        .isZero();
    assertThat(jdbc.sql("SELECT COUNT(*) FROM rate_curve_point").query(Long.class).single())
        .isZero();
  }
}
