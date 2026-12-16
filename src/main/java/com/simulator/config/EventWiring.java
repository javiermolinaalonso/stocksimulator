package com.simulator.config;

import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.event.BaseEventCalendar;
import com.simulator.domain.option.OptionExpiryCalendar;
import com.simulator.domain.port.EventCalendarRepository;
import com.simulator.service.IdGenerator;
import com.simulator.service.ScheduledEventService;
import com.simulator.service.SimulationService;
import com.simulator.service.properties.EventCalendarProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(EventCalendarProperties.class)
public class EventWiring {

  @Bean
  BaseEventCalendar baseEventCalendar(
      EventCalendarProperties properties,
      TradingCalendar calendar,
      OptionExpiryCalendar expiryCalendar) {
    return new BaseEventCalendar(properties.parameters(), calendar, expiryCalendar);
  }

  @Bean
  ScheduledEventService scheduledEventService(
      SimulationService simulations,
      EventCalendarRepository repository,
      BaseEventCalendar base,
      IdGenerator ids) {
    return new ScheduledEventService(simulations, repository, base, ids);
  }
}
