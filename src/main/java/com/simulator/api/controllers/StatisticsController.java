package com.simulator.api.controllers;

import com.simulator.api.mappers.StatisticsMapper;
import com.simulator.api.response.StatisticsReportDto;
import com.simulator.service.StatisticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/simulations/{simulationId}")
@Tag(name = "Statistics")
public class StatisticsController {

  private final StatisticsService service;

  public StatisticsController(StatisticsService service) {
    this.service = service;
  }

  @GetMapping("/paths/{pathIndex}/statistics")
  @Operation(
      operationId = "getPathStatistics",
      summary = "Stylized facts of one scenario; computed on demand, not stored")
  @ApiResponse(
      responseCode = "200",
      description = "Statistics report of the scenario",
      content =
          @Content(
              mediaType = "application/json",
              schema = @Schema(implementation = StatisticsReportDto.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Simulation or scenario not found",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  public StatisticsReportDto path(@PathVariable UUID simulationId, @PathVariable int pathIndex) {
    return StatisticsMapper.toResponse(service.report(simulationId, pathIndex));
  }

  @GetMapping("/statistics")
  @Operation(
      operationId = "getMeanStatistics",
      summary = "Stylized facts averaged over all scenarios; computed on demand")
  @ApiResponse(
      responseCode = "200",
      description = "Statistics report of the mean of all scenarios",
      content =
          @Content(
              mediaType = "application/json",
              schema = @Schema(implementation = StatisticsReportDto.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Simulation not found",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  public StatisticsReportDto mean(@PathVariable UUID simulationId) {
    return StatisticsMapper.toResponse(service.meanReport(simulationId));
  }
}
