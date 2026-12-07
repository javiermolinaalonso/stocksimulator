package com.simulator.api.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Statistics of one metric across scenarios; worst and best follow the metric")
public record DistributionDto(
    double mean, double median, double p5, double p95, double worst, double best) {}
