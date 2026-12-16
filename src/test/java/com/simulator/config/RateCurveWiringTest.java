package com.simulator.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.simulator.domain.port.RateCurveRepository;
import com.simulator.domain.rates.RateSeries;
import com.simulator.persistence.sqlite.SqliteRateCurveStore;
import com.simulator.service.RateCurveService;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

// Base propia: los puntos guardados aquí no deben verse desde otros contextos de Spring.
@SpringBootTest(
    properties = "simulator.database.file=target/test-data/rate-curve-wiring-${random.uuid}.db")
class RateCurveWiringTest {

  private static final LocalDate DEC_15 = LocalDate.of(2026, 12, 15);
  private static final LocalDate DEC_16 = LocalDate.of(2026, 12, 16);

  @Autowired private ApplicationContext context;
  @Autowired private RateCurveRepository repository;
  @Autowired private RateCurveService service;

  @Test
  void publishes_the_rate_curve_beans() {
    var factory = ((ConfigurableApplicationContext) context).getBeanFactory();

    assertThat(context.getBeansOfType(RateCurveRepository.class)).hasSize(1);
    assertThat(repository).isInstanceOf(SqliteRateCurveStore.class);
    assertThat(context.getBeansOfType(RateCurveService.class)).hasSize(1);
    assertThat(List.of("rateCurveRepository", "rateCurveService"))
        .allSatisfy(name ->
            assertThat(factory.getBeanDefinition(name).getFactoryBeanName())
                .as(name)
                .isEqualTo("rateCurveWiring"));
  }

  @Test
  void stored_points_reach_the_service() {
    repository.saveAll(
        List.of(RateSeries.IRX.point(DEC_15, 42.72), RateSeries.FVX.point(DEC_15, 46.73)));

    assertThat(service.at(DEC_16).rate(1.0)).isCloseTo(0.04396661587887907577, within(1e-15));
  }
}
