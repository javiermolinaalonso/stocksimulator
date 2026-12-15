package com.simulator.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.option.ExpiryTenor;
import com.simulator.domain.option.OptionChains;
import com.simulator.service.OptionChainReport;
import com.simulator.service.OptionChainService;
import com.simulator.service.SimulationService;
import com.simulator.service.properties.OptionChainProperties;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

@SpringBootTest
class OptionWiringTest {

  private static final LocalDate SATURDAY = LocalDate.of(2026, 1, 3);
  private static final LocalDate MONDAY = LocalDate.of(2026, 1, 5);

  @Autowired private ApplicationContext context;
  @Autowired private SimulationService simulations;

  @TestConfiguration
  @EnableConfigurationProperties(OptionChainProperties.class)
  static class MinimalConfig {}

  @Test
  void publishes_the_option_chain_service() {
    assertThat(context.getBeansOfType(OptionChainService.class)).hasSize(1);
    assertThat(context.getBeansOfType(OptionChains.class)).hasSize(1);
  }

  @Test
  void reads_the_risk_free_rate_from_application_yml() {
    assertThat(context.getBean(OptionChainProperties.class).riskFreeRate()).isEqualTo(0.04);
  }

  @Test
  void shares_the_trading_calendar() {
    assertThat(context.getBeansOfType(TradingCalendar.class)).hasSize(1);
    TradingCalendar calendar = context.getBean(TradingCalendar.class);

    assertThat(calendar.isTradingDay(SATURDAY)).isFalse();
    assertThat(calendar.isTradingDay(MONDAY)).isTrue();
  }

  @Test
  void override_of_the_risk_free_rate() {
    new ApplicationContextRunner()
        .withUserConfiguration(MinimalConfig.class)
        .withPropertyValues("simulator.options.risk-free-rate=0.05")
        .run(ctx ->
            assertThat(ctx.getBean(OptionChainProperties.class).riskFreeRate()).isEqualTo(0.05));
  }

  @Test
  void rejects_a_non_finite_risk_free_rate() {
    new ApplicationContextRunner()
        .withUserConfiguration(MinimalConfig.class)
        .withPropertyValues("simulator.options.risk-free-rate=NaN")
        .run(ctx -> assertThat(ctx).hasFailed());
  }

  @Test
  void option_beans_are_declared_in_option_wiring() {
    var factory = ((ConfigurableApplicationContext) context).getBeanFactory();
    List<String> optionBeans =
        List.of(
            "volatilitySurfaceProfiles",
            "impliedVolatilitySurfaces",
            "optionExpiryCalendar",
            "optionChains",
            "optionChainService");
    List<String> simulationBeans = List.of("tradingCalendar", "simulationEngine");

    assertThat(optionBeans)
        .allSatisfy(name ->
            assertThat(factory.getBeanDefinition(name).getFactoryBeanName())
                .as(name)
                .isEqualTo("optionWiring"));
    assertThat(simulationBeans)
        .allSatisfy(name ->
            assertThat(factory.getBeanDefinition(name).getFactoryBeanName())
                .as(name)
                .isEqualTo("simulationWiring"));
  }

  @Test
  void chain_end_to_end() {
    SimulationResult simulation = simulations.simulate(TestSimulations.config(1, 300));
    LocalDate session = simulation.paths().getFirst().candles().get(260).date();

    OptionChainReport report =
        context.getBean(OptionChainService.class).chain(simulation.id(), 0, session);

    assertThat(report.chain().riskFreeRate()).isEqualTo(0.04);
    assertThat(report.chain().expiries().getFirst().tenor()).isEqualTo(ExpiryTenor.ZERO_DTE);
  }
}
