package com.simulator.config;

import com.simulator.domain.port.MarketSnapshotRepository;
import com.simulator.persistence.marketfiles.MarketFileReader;
import com.simulator.persistence.sqlite.SqliteMarketSnapshotStore;
import com.simulator.service.CalibrationReportFormatter;
import com.simulator.service.CalibrationService;
import com.simulator.service.IdGenerator;
import com.simulator.service.MarketDataImportService;
import com.simulator.service.RateCurveService;
import com.simulator.service.SimulationService;
import com.simulator.service.properties.CalibrationProperties;
import com.simulator.service.properties.OptionSurfaceProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

@Configuration
@EnableConfigurationProperties({CalibrationProperties.class, OptionSurfaceProperties.class})
public class CalibrationWiring {

  @Bean
  @DependsOnDatabaseInitialization
  SqliteMarketSnapshotStore marketSnapshotRepository(
      JdbcClient jdbc, TransactionOperations transactions) {
    return new SqliteMarketSnapshotStore(jdbc, transactions);
  }

  @Bean
  MarketFileReader marketFileReader() {
    return new MarketFileReader();
  }

  @Bean
  MarketDataImportService marketDataImportService(
      MarketSnapshotRepository snapshots, SimulationService simulations, IdGenerator ids) {
    return new MarketDataImportService(snapshots, simulations, ids);
  }

  @Bean
  CalibrationService calibrationService(
      MarketSnapshotRepository snapshots,
      SimulationService simulations,
      RateCurveService rates,
      OptionSurfaceProperties surface,
      CalibrationProperties properties) {
    return new CalibrationService(snapshots, simulations, rates, surface, properties);
  }

  @Bean
  CalibrationReportFormatter calibrationReportFormatter() {
    return new CalibrationReportFormatter();
  }

  @Bean
  CalibrationCommandRunner calibrationCommandRunner(
      MarketFileReader reader,
      RateCurveService rates,
      MarketDataImportService imports,
      CalibrationService calibration,
      CalibrationReportFormatter formatter) {
    return new CalibrationCommandRunner(reader, rates, imports, calibration, formatter);
  }
}
