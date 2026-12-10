package com.simulator.api.controllers;

import com.simulator.api.mappers.StrategySimulationMapper;
import com.simulator.api.request.BacktestRequestDto;
import com.simulator.api.request.StrategySimulationRequestDto;
import com.simulator.api.response.StrategyScenarioDetailDto;
import com.simulator.api.response.StrategySimulationResponseDto;
import com.simulator.domain.backtest.BacktestSettings;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.service.StrategySimulationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/strategy-simulations")
@Tag(name = "Strategy simulations")
public class StrategySimulationController {

  private final StrategySimulationService service;

  private final PriceModels models;

  public StrategySimulationController(StrategySimulationService service, PriceModels models) {
    this.service = service;
    this.models = models;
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
    return StrategySimulationMapper.toResponse(
        service.run(
            StrategySimulationMapper.toConfig(request, models),
            strategy.strategyId(),
            parametersOf(strategy),
            settingsOf(strategy)));
  }

  @PostMapping("/scenarios/{index}")
  @Operation(
      operationId = "runStrategyScenario",
      summary = "Re-run one scenario with its candles, trades and indicators; not stored")
  @ApiResponse(
      responseCode = "200",
      description = "Candles, metrics, trades and indicators of the scenario",
      content =
          @Content(
              mediaType = "application/json",
              schema = @Schema(implementation = StrategyScenarioDetailDto.class)))
  @ApiResponse(
      responseCode = "400",
      description =
          "Invalid request, limits exceeded, unknown strategy or invalid strategy parameters",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Scenario index outside the simulated range",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  public StrategyScenarioDetailDto scenario(
      @PathVariable int index, @Valid @RequestBody StrategySimulationRequestDto request) {
    BacktestRequestDto strategy = request.strategy();
    SimulationConfig config = StrategySimulationMapper.toConfig(request, models);
    return StrategySimulationMapper.toDetail(
        service.scenario(
            config, index, strategy.strategyId(), parametersOf(strategy), settingsOf(strategy)),
        config.model(),
        models);
  }

  private static Map<String, String> parametersOf(BacktestRequestDto strategy) {
    return strategy.parameters() == null ? Map.of() : strategy.parameters();
  }

  private static BacktestSettings settingsOf(BacktestRequestDto strategy) {
    return new BacktestSettings(strategy.initialCapital(), strategy.commissionPercent());
  }
}
