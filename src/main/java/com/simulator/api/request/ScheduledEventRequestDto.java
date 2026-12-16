package com.simulator.api.request;

import com.simulator.api.response.ScheduledEventTypeDto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record ScheduledEventRequestDto(
    @NotNull @Schema(description = "Day of the event", example = "2026-12-24") LocalDate date,
    @NotNull ScheduledEventTypeDto type,
    @Schema(
            description =
                "Expected standard deviation of the log-return as a fraction (0.05 = 5 %), above 0"
                    + " and at most 1; the default expected move of the calendar when omitted",
            example = "0.05",
            nullable = true)
        Double expectedMove) {}
