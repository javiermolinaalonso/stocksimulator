package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public record TradeDto(
    LocalDate entryDate,
    double entryPrice,
    LocalDate exitDate,
    double exitPrice,
    double shares,
    @Schema(description = "Capital invested at entry") double entryCapital,
    @Schema(description = "Capital recovered at exit") double exitCapital,
    double profit,
    @Schema(description = "Trade return in percent") double returnPercent,
    @Schema(description = "True when the position was force-closed at the last candle")
        boolean closedAtEnd) {}
