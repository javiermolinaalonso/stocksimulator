package com.simulator.api.controllers;

import com.simulator.api.mappers.SimulationMapper;
import com.simulator.api.request.SimulationRequestDto;
import com.simulator.api.response.SimulationResponseDto;
import com.simulator.api.response.SimulationSummaryDto;
import com.simulator.domain.engine.PriceModels;
import com.simulator.service.SimulationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/simulations")
@Tag(name = "Simulations")
public class SimulationController {

  private final SimulationService service;

  private final PriceModels models;

  public SimulationController(SimulationService service, PriceModels models) {
    this.service = service;
    this.models = models;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Run a deterministic simulation and store the result")
  @ApiResponse(
      responseCode = "400",
      description = "Invalid request or configured limit exceeded",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  public SimulationResponseDto simulate(@Valid @RequestBody SimulationRequestDto request) {
    return SimulationMapper.toResponse(
        service.simulate(SimulationMapper.toConfig(request, models)), models);
  }

  @GetMapping
  @Operation(summary = "List generated simulations, newest first")
  public List<SimulationSummaryDto> findAll() {
    return service.findAll().stream().map(SimulationMapper::toSummary).toList();
  }

  @GetMapping("/{id}")
  @Operation(summary = "Fetch a stored simulation by id")
  @ApiResponse(
      responseCode = "404",
      description = "Simulation not found",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  public SimulationResponseDto findById(@PathVariable UUID id) {
    return SimulationMapper.toResponse(service.findById(id), models);
  }
}
