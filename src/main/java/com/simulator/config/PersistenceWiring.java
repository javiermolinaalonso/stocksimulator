package com.simulator.config;

import com.simulator.domain.port.EventCalendarRepository;
import com.simulator.domain.port.SimulationRepository;
import com.simulator.persistence.EventCalendarStore;
import com.simulator.persistence.InMemorySimulationRepository;
import com.simulator.persistence.WatchlistRepository;
import com.simulator.persistence.sqlite.SqliteEventCalendarStore;
import com.simulator.persistence.sqlite.SqliteRealTickerStore;
import com.simulator.service.properties.DatabaseProperties;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.sql.DataSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

@Configuration
@EnableConfigurationProperties(DatabaseProperties.class)
public class PersistenceWiring {

  @Bean
  DataSource dataSource(DatabaseProperties properties) {
    Path file = properties.file().toAbsolutePath();
    try {
      Files.createDirectories(file.getParent());
    } catch (IOException e) {
      throw new UncheckedIOException("cannot create the database directory for " + file, e);
    }
    return DataSourceBuilder.create().url("jdbc:sqlite:" + file).build();
  }

  @Bean
  @DependsOnDatabaseInitialization
  JdbcClient jdbcClient(DataSource dataSource) {
    return JdbcClient.create(dataSource);
  }

  @Bean
  @DependsOnDatabaseInitialization
  SqliteRealTickerStore sqliteRealTickerStore(JdbcClient jdbc, TransactionOperations transactions) {
    return new SqliteRealTickerStore(jdbc, transactions);
  }

  @Bean
  @DependsOnDatabaseInitialization
  SimulationRepository simulationRepository(SqliteRealTickerStore realTickers) {
    return new WatchlistRepository(new InMemorySimulationRepository(), realTickers);
  }

  @Bean
  @DependsOnDatabaseInitialization
  SqliteEventCalendarStore sqliteEventCalendarStore(
      JdbcClient jdbc, TransactionOperations transactions) {
    return new SqliteEventCalendarStore(jdbc, transactions);
  }

  @Bean
  @DependsOnDatabaseInitialization
  EventCalendarRepository eventCalendarRepository(SqliteEventCalendarStore store) {
    return new EventCalendarStore(store);
  }
}
