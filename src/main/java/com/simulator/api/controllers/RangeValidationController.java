package com.simulator.api.controllers;

import com.simulator.api.mappers.RangeValidationMapper;
import com.simulator.api.response.RangeValidationDto;
import com.simulator.domain.forecast.Forecaster;
import com.simulator.service.RangeValidationQuery;
import com.simulator.service.RangeValidationService;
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
public class RangeValidationController {

  private final RangeValidationService service;

  public RangeValidationController(RangeValidationService service) {
    this.service = service;
  }

  @GetMapping("/paths/{pathIndex}/forecast/validation")
  @Operation(
      operationId = "getForecastValidation",
      summary =
          "Checks, for every session of a period, whether the price range forecast from that"
              + " session held at its horizon; computed on demand, which may take minutes, not"
              + " stored")
  @ApiResponse(
      responseCode = "200",
      description = "Validation of the period",
      content =
          @Content(
              mediaType = "application/json",
              schema = @Schema(implementation = RangeValidationDto.class)))
  @ApiResponse(
      responseCode = "400",
      description =
          "Inverted period, period with no session or no session that can be evaluated, invalid"
              + " intervals, unknown model, or a horizon outside 1 to "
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
  public RangeValidationDto validation(
      @PathVariable UUID simulationId,
      @PathVariable int pathIndex,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "gjr-garch-t") String model,
      @RequestParam(defaultValue = "14") int horizon,
      @RequestParam(defaultValue = "50") int inner,
      @RequestParam(defaultValue = "90") int outer) {
    return RangeValidationMapper.toResponse(
        service.validate(
            new RangeValidationQuery(
                simulationId, pathIndex, from, to, model, horizon, inner, outer)));
  }
}
