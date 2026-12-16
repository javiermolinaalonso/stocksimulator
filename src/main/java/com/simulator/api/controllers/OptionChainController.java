package com.simulator.api.controllers;

import com.simulator.api.mappers.OptionChainMapper;
import com.simulator.api.response.OptionChainDto;
import com.simulator.domain.option.CandleVolatility;
import com.simulator.service.OptionChainReport;
import com.simulator.service.OptionChainService;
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
@Tag(name = "Options")
public class OptionChainController {

  private final OptionChainService service;

  public OptionChainController(OptionChainService service) {
    this.service = service;
  }

  @GetMapping("/paths/{pathIndex}/option-chain")
  @Operation(
      operationId = "getOptionChain",
      summary =
          "Option chain of a session of a simulated or imported stock, valued with the volatility"
              + " estimated from its candles up to that session; computed on demand, not stored")
  @ApiResponse(
      responseCode = "200",
      description = "Option chain of the session",
      content =
          @Content(
              mediaType = "application/json",
              schema = @Schema(implementation = OptionChainDto.class)))
  @ApiResponse(
      responseCode = "400",
      description =
          "Not a session of the path, a session with fewer than "
              + CandleVolatility.HISTORY_SESSIONS
              + " previous sessions, or an expiry that is not listed",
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
  public OptionChainDto chain(
      @PathVariable UUID simulationId,
      @PathVariable int pathIndex,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate session,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate expiry) {
    OptionChainReport report =
        expiry == null
            ? service.chain(simulationId, pathIndex, session)
            : service.chain(simulationId, pathIndex, session, expiry);
    return OptionChainMapper.toResponse(report);
  }
}
