package com.simulator.api.response;

import java.time.LocalDate;
import java.util.UUID;

public record SimulationSummaryDto(
    UUID id,
    String ticker,
    LocalDate firstDate,
    LocalDate lastDate,
    int days,
    double firstClose,
    double lastClose,
    double changePercent,
    AssetSourceDto source) {}
