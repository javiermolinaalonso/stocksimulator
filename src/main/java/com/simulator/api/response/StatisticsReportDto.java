package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record StatisticsReportDto(
    UUID id,
    String ticker,
    AssetSourceDto source,
    LocalDate firstDate,
    LocalDate lastDate,
    int sessions,
    @Schema(description = "Daily returns the statistics are computed from") int returns,
    int pathCount,
    @Schema(description = "Scenario analysed; null for the mean of all paths", nullable = true)
        Integer pathIndex,
    @Schema(description = "True when there are too few returns for reliable tail statistics")
        boolean shortSample,
    @Schema(description = "Returns from which the sample is no longer short") int reliableReturns,
    List<StatisticsSectionDto> sections) {}
