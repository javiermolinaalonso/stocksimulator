package com.simulator.config;

import com.simulator.domain.port.RateCurveRepository;
import com.simulator.persistence.sqlite.SqliteRateCurveStore;
import com.simulator.service.RateCurveService;
import com.simulator.service.properties.OptionChainProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

@Configuration
@EnableConfigurationProperties(OptionChainProperties.class)
public class RateCurveWiring {

  @Bean
  @DependsOnDatabaseInitialization
  SqliteRateCurveStore rateCurveRepository(JdbcClient jdbc, TransactionOperations transactions) {
    return new SqliteRateCurveStore(jdbc, transactions);
  }

  @Bean
  RateCurveService rateCurveService(
      RateCurveRepository repository, OptionChainProperties properties) {
    return new RateCurveService(repository, properties);
  }
}
