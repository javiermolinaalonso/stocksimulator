package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.UUID;

public record ScheduledEventDto(
    UUID id,
    LocalDate date,
    ScheduledEventTypeDto type,
    @Schema(
            description =
                "Expected standard deviation of the log-return of the event, as a fraction"
                    + " (0.05 = 5 %)",
            example = "0.05")
        double expectedMove) {}
