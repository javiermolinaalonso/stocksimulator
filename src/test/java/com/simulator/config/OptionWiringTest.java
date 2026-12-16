package com.simulator.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.option.EquitySurfaceProfile;
import com.simulator.domain.option.ExpiryTenor;
import com.simulator.domain.option.ImpliedVolatilitySurfaces;
import com.simulator.domain.option.OptionChains;
import com.simulator.service.OptionChainReport;
import com.simulator.service.OptionChainService;
import com.simulator.service.SimulationService;
import com.simulator.service.properties.OptionChainProperties;
import com.simulator.service.properties.OptionSurfaceProperties;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;

@SpringBootTest
class OptionWiringTest {

  private static final LocalDate SATURDAY = LocalDate.of(2026, 1, 3);
  private static final LocalDate MONDAY = LocalDate.of(2026, 1, 5);

  @Autowired private ApplicationContext context;
  @Autowired private SimulationService simulations;

  @TestConfiguration
  @EnableConfigurationProperties({OptionChainProperties.class, OptionSurfaceProperties.class})
  static class MinimalConfig {}

  // Sin @TestConfiguration: el contexto completo del @SpringBootTest la recogería y duplicaría
  // beans.
  static class OptionOnlyBeans {
    @Bean
    TradingCalendar tradingCalendar() {
      return TradingCalendar.weekdays();
    }

    @Bean
    SimulationService simulationService() {
      return Mockito.mock(SimulationService.class);
    }
  }

  private static ApplicationContextRunner optionOnlyRunner() {
    return new ApplicationContextRunner()
        .withUserConfiguration(OptionOnlyBeans.class, OptionWiring.class);
  }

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

  @Test
  void volatility_surface_profiles_is_no_longer_a_bean() {
    assertThat(context.containsBean("volatilitySurfaceProfiles")).isFalse();
  }

  @Test
  void binds_the_standard_surface_profile() {
    assertThat(context.getBean(OptionSurfaceProperties.class).profile())
        .isEqualTo(EquitySurfaceProfile.standard());
  }

  @Test
  void option_wiring_builds_the_chain_without_price_models_or_engine() {
    optionOnlyRunner()
        .run(ctx -> {
          assertThat(ctx).hasNotFailed();
          assertThat(ctx).hasSingleBean(ImpliedVolatilitySurfaces.class);
          assertThat(ctx).hasSingleBean(OptionChains.class);
          assertThat(ctx).hasSingleBean(OptionChainService.class);
          assertThat(ctx).doesNotHaveBean("volatilitySurfaceProfiles");
          assertThat(ctx.getBean(OptionSurfaceProperties.class).profile())
              .isEqualTo(EquitySurfaceProfile.standard());
        });
  }

  @Test
  void override_of_the_surface_profile() {
    optionOnlyRunner()
        .withPropertyValues(
            "simulator.options.surface.max-skew=0.2",
            "simulator.options.surface.volatility-risk-premium=0.03")
        .run(ctx -> {
          assertThat(ctx).hasNotFailed();
          assertThat(ctx.getBean(OptionSurfaceProperties.class).profile())
              .isEqualTo(new EquitySurfaceProfile(0.03, 5.0, 0.0, 0.2));
        });
  }

  @Test
  void rejects_a_zero_mean_reversion_speed() {
    optionOnlyRunner()
        .withPropertyValues("simulator.options.surface.mean-reversion-speed=0")
        .run(ctx -> {
          assertThat(ctx).hasFailed();
          assertThat(ctx.getStartupFailure())
              .rootCause()
              .isInstanceOf(IllegalArgumentException.class)
              .hasMessageContaining("velocidad de reversión");
        });
  }

  @Test
  void rejects_an_invalid_surface_profile() {
    new ApplicationContextRunner()
        .withUserConfiguration(MinimalConfig.class)
        .withPropertyValues("simulator.options.surface.min-skew=0.5")
        .run(ctx -> assertThat(ctx).hasFailed());
  }
}
