package com.simulator.api.controllers;

import com.simulator.api.mappers.SimulationMapper;
import com.simulator.api.request.TickerImportRequestDto;
import com.simulator.api.response.SimulationResponseDto;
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

  public TickerImportController(TickerImportService service) {
    this.service = service;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Import the daily history of a real ticker into the watchlist")
  @ApiResponse(
      responseCode = "400",
      description = "Invalid ticker or period, or unknown ticker",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "502",
      description = "Yahoo Finance unavailable",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  public SimulationResponseDto importTicker(@Valid @RequestBody TickerImportRequestDto request) {
    return SimulationMapper.toResponse(
        service.importTicker(request.ticker(), request.from(), request.to()));
  }
}
