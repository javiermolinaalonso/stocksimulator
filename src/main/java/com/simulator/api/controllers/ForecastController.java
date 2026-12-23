package com.simulator.api.controllers;

import com.simulator.api.mappers.ForecastMapper;
import com.simulator.api.response.ForecastDto;
import com.simulator.domain.forecast.Forecaster;
import com.simulator.service.ForecastService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/simulations/{simulationId}")
@Tag(name = "Forecasting")
public class ForecastController {

  private final ForecastService service;

  public ForecastController(ForecastService service) {
    this.service = service;
  }

  @GetMapping("/paths/{pathIndex}/forecast")
  @Operation(
      operationId = "getForecast",
      summary =
          "Price and volatility fan of the sessions after a session of a simulated or imported"
              + " stock, estimated from its candles up to that session; computed on demand, not"
              + " stored")
  @ApiResponse(
      responseCode = "200",
      description = "Forecast from the session",
      content =
          @Content(
              mediaType = "application/json",
              schema = @Schema(implementation = ForecastDto.class)))
  @ApiResponse(
      responseCode = "400",
      description =
          "Not a session of the path, not enough history for the model, unknown model, or a horizon"
              + " outside 1 to "
              + Forecaster.MAX_HORIZON,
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
  @ApiResponse(
      responseCode = "422",
      description = "The model estimation does not converge",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  public ForecastDto forecast(
      @PathVariable UUID simulationId,
      @PathVariable int pathIndex,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate session,
      @RequestParam(defaultValue = "gbm") String model,
      @RequestParam(defaultValue = "" + Forecaster.DEFAULT_HORIZON) int horizon) {
    return ForecastMapper.toResponse(
        service.forecast(simulationId, pathIndex, session, model, horizon));
  }
}
