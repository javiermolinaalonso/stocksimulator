package com.simulator.api.controllers;

import com.simulator.api.mappers.ScheduledEventMapper;
import com.simulator.api.request.ScheduledEventRequestDto;
import com.simulator.api.response.ScheduledEventCalendarDto;
import com.simulator.api.response.ScheduledEventDto;
import com.simulator.service.ScheduledEventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/simulations/{simulationId}/events")
@Tag(name = "Scheduled events")
public class ScheduledEventController {

  private final ScheduledEventService service;

  public ScheduledEventController(ScheduledEventService service) {
    this.service = service;
  }

  @GetMapping
  @Operation(
      operationId = "listScheduledEvents",
      summary = "Event calendar of a simulated or imported asset, with its default expected move")
  @ApiResponse(
      responseCode = "200",
      description = "Calendar ordered by date, type and id",
      content =
          @Content(
              mediaType = "application/json",
              schema = @Schema(implementation = ScheduledEventCalendarDto.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Simulation not found",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  public ScheduledEventCalendarDto list(@PathVariable UUID simulationId) {
    return ScheduledEventMapper.toResponse(
        service.calendar(simulationId), service.defaultExpectedMove());
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      operationId = "createScheduledEvent",
      summary = "Adds an event to the calendar of the asset")
  @ApiResponse(
      responseCode = "201",
      description = "Event created",
      content =
          @Content(
              mediaType = "application/json",
              schema = @Schema(implementation = ScheduledEventDto.class)))
  @ApiResponse(
      responseCode = "400",
      description =
          "Missing date or type, unreadable body, expected move out of range or an event of the"
              + " same type already on that day",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Simulation not found",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  public ScheduledEventDto create(
      @PathVariable UUID simulationId, @Valid @RequestBody ScheduledEventRequestDto request) {
    return ScheduledEventMapper.toResponse(
        service.add(
            simulationId,
            request.date(),
            ScheduledEventMapper.toDomain(request.type()),
            request.expectedMove()));
  }

  @PutMapping("/{eventId}")
  @Operation(
      operationId = "updateScheduledEvent",
      summary = "Replaces an event of the calendar of the asset")
  @ApiResponse(
      responseCode = "200",
      description = "Event replaced",
      content =
          @Content(
              mediaType = "application/json",
              schema = @Schema(implementation = ScheduledEventDto.class)))
  @ApiResponse(
      responseCode = "400",
      description =
          "Missing date or type, unreadable body, expected move out of range or an event of the"
              + " same type already on that day",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Simulation or event not found",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  public ScheduledEventDto update(
      @PathVariable UUID simulationId,
      @PathVariable UUID eventId,
      @Valid @RequestBody ScheduledEventRequestDto request) {
    return ScheduledEventMapper.toResponse(
        service.update(
            simulationId,
            eventId,
            request.date(),
            ScheduledEventMapper.toDomain(request.type()),
            request.expectedMove()));
  }

  @DeleteMapping("/{eventId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(
      operationId = "deleteScheduledEvent",
      summary = "Removes an event from the calendar of the asset")
  @ApiResponse(responseCode = "204", description = "Event removed")
  @ApiResponse(
      responseCode = "404",
      description = "Simulation or event not found",
      content =
          @Content(
              mediaType = "application/problem+json",
              schema = @Schema(implementation = ProblemDetail.class)))
  public void delete(@PathVariable UUID simulationId, @PathVariable UUID eventId) {
    service.delete(simulationId, eventId);
  }
}
