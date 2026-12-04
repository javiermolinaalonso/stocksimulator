package com.simulator.api.controllers;

import com.simulator.api.mappers.BacktestMapper;
import com.simulator.api.request.BacktestRequestDto;
import com.simulator.api.response.BacktestResponseDto;
import com.simulator.domain.backtest.BacktestSettings;
import com.simulator.service.BacktestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/simulations/{simulationId}/paths/{pathIndex}/backtests")
@Tag(name = "Backtests")
public class BacktestController {

  private final BacktestService service;

  public BacktestController(BacktestService service) {
    this.service = service;
  }

  @PostMapping
  @Operation(summary = "Run a strategy backtest on one scenario; computed on demand, not stored")
  @ApiResponse(
      responseCode = "200",
      description = "Backtest result",
      content =
          @Content(
              mediaType = "application/json",
              schema = @Schema(implementation = BacktestResponseDto.class)))
  @ApiResponse(
      responseCode = "400",
      description = "Invalid request, unknown strategy or invalid strategy parameters",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Simulation or scenario not found",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  public BacktestResponseDto run(
      @PathVariable UUID simulationId,
      @PathVariable int pathIndex,
      @Valid @RequestBody BacktestRequestDto request) {
    Map<String, String> parameters = request.parameters() == null ? Map.of() : request.parameters();
    BacktestSettings settings =
        new BacktestSettings(request.initialCapital(), request.commissionPercent());
    return BacktestMapper.toResponse(
        simulationId,
        pathIndex,
        request.strategyId(),
        service.run(simulationId, pathIndex, request.strategyId(), parameters, settings));
  }
}
