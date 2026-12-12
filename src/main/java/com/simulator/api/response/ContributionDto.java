package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public record ContributionDto(
    LocalDate date, @Schema(description = "Amount contributed on that date") double amount) {}
