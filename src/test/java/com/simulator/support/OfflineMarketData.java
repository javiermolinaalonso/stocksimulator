package com.simulator.support;

import java.time.Clock;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

// Compartido por los tests que levantan la aplicación sin red. Nombres de método distintos a los de
// MarketDataWiring: Spring Boot no permite sobrescribir
// beans por nombre, y @Primary hace que el adaptador real exista pero nunca se use.
@TestConfiguration
public class OfflineMarketData {

  @Bean
  @Primary
  FakeMarketDataSource fakeMarketDataSource() {
    return new FakeMarketDataSource();
  }

  @Bean
  @Primary
  Clock fixedTestClock() {
    return TestMarketData.CLOCK;
  }
}
