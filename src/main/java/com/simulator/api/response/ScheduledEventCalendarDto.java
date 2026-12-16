package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record ScheduledEventCalendarDto(
    @Schema(
            description = "Expected move applied when an event is saved without one",
            example = "0.05")
        double defaultExpectedMove,
    @Schema(description = "Events ordered by date, type and id") List<ScheduledEventDto> events) {}
