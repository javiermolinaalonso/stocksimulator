package com.simulator.api.controllers;

import com.simulator.api.mappers.SimulationMapper;
import com.simulator.api.request.TickerImportRequestDto;
import com.simulator.api.response.SimulationResponseDto;
import com.simulator.domain.engine.PriceModels;
import com.simulator.service.TickerImportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ticker-imports")
@Tag(name = "Ticker imports")
public class TickerImportController {

  private final TickerImportService service;

  private final PriceModels models;

  public TickerImportController(TickerImportService service, PriceModels models) {
    this.service = service;
    this.models = models;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Import the daily history of a real ticker into the watchlist")
  @ApiResponse(
      responseCode = "400",
      description =
          "Invalid ticker or period, unknown ticker or ticker outside the plan of the key",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "429",
      description = "Twelve Data rate limit reached",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "503",
      description = "Twelve Data API key not configured",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "502",
      description = "Twelve Data unavailable",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  public SimulationResponseDto importTicker(@Valid @RequestBody TickerImportRequestDto request) {
    return SimulationMapper.toResponse(
        service.importTicker(request.ticker(), request.from(), request.to()), models);
  }
}
