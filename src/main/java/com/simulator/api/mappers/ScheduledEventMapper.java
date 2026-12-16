package com.simulator.api.mappers;

import com.simulator.api.response.ScheduledEventCalendarDto;
import com.simulator.api.response.ScheduledEventDto;
import com.simulator.api.response.ScheduledEventTypeDto;
import com.simulator.domain.event.EventCalendar;
import com.simulator.domain.event.ScheduledEvent;
import com.simulator.domain.event.ScheduledEventType;

public final class ScheduledEventMapper {

  private ScheduledEventMapper() {}

  public static ScheduledEventDto toResponse(ScheduledEvent event) {
    return new ScheduledEventDto(
        event.id(), event.date(), toResponse(event.type()), event.expectedMove());
  }

  public static ScheduledEventTypeDto toResponse(ScheduledEventType type) {
    return ScheduledEventTypeDto.valueOf(type.name());
  }

  public static ScheduledEventType toDomain(ScheduledEventTypeDto type) {
    return ScheduledEventType.valueOf(type.name());
  }

  public static ScheduledEventCalendarDto toResponse(
      EventCalendar calendar, double defaultExpectedMove) {
    return new ScheduledEventCalendarDto(
        defaultExpectedMove,
        calendar.events().stream().map(ScheduledEventMapper::toResponse).toList());
  }
}
