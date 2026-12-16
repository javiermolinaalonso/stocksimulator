package com.simulator.api.mappers;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.api.response.ScheduledEventCalendarDto;
import com.simulator.api.response.ScheduledEventDto;
import com.simulator.api.response.ScheduledEventTypeDto;
import com.simulator.domain.event.EventCalendar;
import com.simulator.domain.event.ScheduledEvent;
import com.simulator.domain.event.ScheduledEventType;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ScheduledEventMapperTest {

  private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000042");
  private static final UUID OTHER_ID = UUID.fromString("00000000-0000-0000-0000-000000000043");
  private static final LocalDate DATE = LocalDate.parse("2026-03-02");

  @Test
  void maps_an_event() {
    ScheduledEventDto dto =
        ScheduledEventMapper.toResponse(
            new ScheduledEvent(ID, DATE, ScheduledEventType.MACRO, 0.0825));

    assertThat(dto.id()).isEqualTo(ID);
    assertThat(dto.date()).isEqualTo(DATE);
    assertThat(dto.type()).isEqualTo(ScheduledEventTypeDto.MACRO);
    assertThat(dto.expectedMove()).isEqualTo(0.0825);
  }

  @ParameterizedTest
  @EnumSource(ScheduledEventType.class)
  void maps_every_type_both_ways(ScheduledEventType type) {
    ScheduledEventTypeDto dto = ScheduledEventTypeDto.valueOf(type.name());

    assertThat(ScheduledEventMapper.toDomain(dto)).isEqualTo(type);
    assertThat(ScheduledEventMapper.toResponse(type)).isEqualTo(dto);
  }

  @Test
  void dto_and_domain_types_have_the_same_names() {
    assertThat(ScheduledEventTypeDto.values())
        .extracting(Enum::name)
        .containsExactlyElementsOf(
            java.util.Arrays.stream(ScheduledEventType.values()).map(Enum::name).toList());
  }

  @Test
  void maps_the_calendar_with_its_default() {
    EventCalendar calendar =
        new EventCalendar(
            List.of(
                new ScheduledEvent(ID, DATE, ScheduledEventType.EARNINGS, 0.05),
                new ScheduledEvent(OTHER_ID, DATE.plusDays(3), ScheduledEventType.NEWS, 0.1)));

    ScheduledEventCalendarDto dto = ScheduledEventMapper.toResponse(calendar, 0.05);

    assertThat(dto.defaultExpectedMove()).isEqualTo(0.05);
    assertThat(dto.events()).extracting(ScheduledEventDto::id).containsExactly(ID, OTHER_ID);
    assertThat(dto.events())
        .extracting(ScheduledEventDto::type)
        .containsExactly(ScheduledEventTypeDto.EARNINGS, ScheduledEventTypeDto.NEWS);
  }

  @Test
  void maps_an_empty_calendar() {
    ScheduledEventCalendarDto dto = ScheduledEventMapper.toResponse(EventCalendar.empty(), 0.05);

    assertThat(dto.events()).isEmpty();
    assertThat(dto.defaultExpectedMove()).isEqualTo(0.05);
  }
}
