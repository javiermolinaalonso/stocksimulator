package com.simulator.api.controllers;

import com.simulator.api.mappers.StrategySimulationMapper;
import com.simulator.api.request.BacktestRequestDto;
import com.simulator.api.request.StrategySimulationRequestDto;
import com.simulator.api.response.StrategySimulationResponseDto;
import com.simulator.domain.backtest.BacktestSettings;
import com.simulator.service.StrategySimulationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/strategy-simulations")
@Tag(name = "Strategy simulations")
public class StrategySimulationController {

  private final StrategySimulationService service;

  public StrategySimulationController(StrategySimulationService service) {
    this.service = service;
  }

  @PostMapping
  @Operation(
      operationId = "runStrategySimulation",
      summary = "Run a strategy over N simulated scenarios; computed on demand, not stored")
  @ApiResponse(
      responseCode = "200",
      description = "Summary, histogram and one row per scenario",
      content =
          @Content(
              mediaType = "application/json",
              schema = @Schema(implementation = StrategySimulationResponseDto.class)))
  @ApiResponse(
      responseCode = "400",
      description =
          "Invalid request, limits exceeded, unknown strategy or invalid strategy parameters",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  public StrategySimulationResponseDto run(
      @Valid @RequestBody StrategySimulationRequestDto request) {
    BacktestRequestDto strategy = request.strategy();
    Map<String, String> parameters =
        strategy.parameters() == null ? Map.of() : strategy.parameters();
    BacktestSettings settings =
        new BacktestSettings(strategy.initialCapital(), strategy.commissionPercent());
    return StrategySimulationMapper.toResponse(
        service.run(
            StrategySimulationMapper.toConfig(request),
            strategy.strategyId(),
            parameters,
            settings));
  }
}
