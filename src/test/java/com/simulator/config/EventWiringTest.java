package com.simulator.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.event.BaseEventCalendar;
import com.simulator.domain.event.EarningsCalendarParameters;
import com.simulator.domain.event.ScheduledEvent;
import com.simulator.domain.event.ScheduledEventType;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.option.OptionExpiryCalendar;
import com.simulator.domain.port.EventCalendarRepository;
import com.simulator.service.IdGenerator;
import com.simulator.service.ScheduledEventService;
import com.simulator.service.SimulationService;
import com.simulator.support.FakeEventCalendarRepository;
import com.simulator.support.TestMarketData;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;

@SpringBootTest
class EventWiringTest {

  private static final int DAYS = 400;
  private static final int SESSIONS_PER_QUARTER = 63;

  @Autowired private ApplicationContext context;
  @Autowired private SimulationService simulations;

  // Sin @TestConfiguration: el contexto completo del @SpringBootTest la recogería y duplicaría
  // beans.
  static class EventOnlyBeans {
    @Bean
    TradingCalendar tradingCalendar() {
      return TradingCalendar.weekdays();
    }

    @Bean
    OptionExpiryCalendar optionExpiryCalendar(TradingCalendar calendar) {
      return new OptionExpiryCalendar(calendar);
    }

    @Bean
    SimulationService simulationService() {
      return Mockito.mock(SimulationService.class);
    }

    @Bean
    EventCalendarRepository eventCalendarRepository() {
      return new FakeEventCalendarRepository();
    }

    @Bean
    IdGenerator idGenerator() {
      return TestMarketData.sequentialIds();
    }
  }

  private static ApplicationContextRunner eventOnlyRunner() {
    return new ApplicationContextRunner()
        .withUserConfiguration(EventOnlyBeans.class, EventWiring.class);
  }

  private SimulationResult simulate(String profileId) {
    return simulations.simulate(
        TestSimulations.config(
            1, DAYS, TestSimulations.gbm(0.08, 0.25).withAssetProfile(profileId)));
  }

  private static long sessionsBetween(TradingCalendar calendar, LocalDate from, LocalDate to) {
    return from.plusDays(1).datesUntil(to.plusDays(1)).filter(calendar::isTradingDay).count();
  }

  @Test
  void publishes_the_calendar_beans() {
    assertThat(context.getBeansOfType(BaseEventCalendar.class)).hasSize(1);
    assertThat(context.getBeansOfType(ScheduledEventService.class)).hasSize(1);
    assertThat(context.getBeansOfType(EventCalendarRepository.class)).hasSize(1);
  }

  @Test
  void binds_the_standard_parameters() {
    assertThat(context.getBean(BaseEventCalendar.class).parameters())
        .isEqualTo(EarningsCalendarParameters.standard());
  }

  @Test
  void event_beans_are_declared_in_event_wiring() {
    var factory = ((ConfigurableApplicationContext) context).getBeanFactory();

    assertThat(List.of("baseEventCalendar", "scheduledEventService"))
        .allSatisfy(name ->
            assertThat(factory.getBeanDefinition(name).getFactoryBeanName())
                .as(name)
                .isEqualTo("eventWiring"));
  }

  @Test
  void builds_the_calendar_beans_without_the_rest_of_the_application() {
    eventOnlyRunner()
        .run(ctx -> {
          assertThat(ctx).hasNotFailed();
          assertThat(ctx).hasSingleBean(BaseEventCalendar.class);
          assertThat(ctx).hasSingleBean(ScheduledEventService.class);
          assertThat(ctx.getBean(BaseEventCalendar.class).parameters())
              .isEqualTo(EarningsCalendarParameters.standard());
        });
  }

  @Test
  void override_of_the_parameters() {
    eventOnlyRunner()
        .withPropertyValues(
            "simulator.events.earnings-interval-sessions=21",
            "simulator.events.default-expected-move=0.08")
        .run(ctx -> {
          assertThat(ctx).hasNotFailed();
          var parameters = ctx.getBean(BaseEventCalendar.class).parameters();
          assertThat(parameters.intervalSessions()).isEqualTo(21);
          assertThat(parameters.expectedMove()).isEqualTo(0.08);
          assertThat(ctx.getBean(ScheduledEventService.class).defaultExpectedMove())
              .isEqualTo(0.08);
        });
  }

  @Test
  void rejects_invalid_parameters() {
    eventOnlyRunner()
        .withPropertyValues("simulator.events.default-expected-move=0")
        .run(ctx -> assertThat(ctx).hasFailed());
  }

  @Test
  void simulated_stock_has_a_base_calendar_end_to_end() {
    var stock = simulate("large-cap");

    var events = context.getBean(ScheduledEventService.class).calendar(stock.id()).events();

    assertThat(events).hasSizeGreaterThanOrEqualTo(6);
    assertThat(events).allSatisfy(e -> assertThat(e.type()).isEqualTo(ScheduledEventType.EARNINGS));
    var dates = events.stream().map(ScheduledEvent::date).toList();
    for (int i = 1; i < dates.size(); i++) {
      assertThat(sessionsBetween(TradingCalendar.weekdays(), dates.get(i - 1), dates.get(i)))
          .as("sessions between earnings %s and %s", i - 1, i)
          .isEqualTo(SESSIONS_PER_QUARTER);
    }
  }

  @Test
  void simulated_global_index_has_no_events_end_to_end() {
    var index = simulate("global-index");

    assertThat(context.getBean(ScheduledEventService.class).calendar(index.id()).events())
        .isEmpty();
  }
}
