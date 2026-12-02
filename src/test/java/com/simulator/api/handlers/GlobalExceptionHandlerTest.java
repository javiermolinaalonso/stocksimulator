package com.simulator.api.handlers;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.service.exceptions.SimulationLimitExceededException;
import com.simulator.service.exceptions.SimulationNotFoundException;
import com.simulator.support.TestSimulations;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

class GlobalExceptionHandlerTest {

  private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

  @Test
  void maps_not_found_to_404() {
    ProblemDetail problem =
        handler.handleNotFound(new SimulationNotFoundException(TestSimulations.ID));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
    assertThat(problem.getTitle()).isEqualTo("Simulation not found");
    assertThat(problem.getDetail()).contains(TestSimulations.ID.toString());
  }

  @Test
  void maps_limit_exceeded_to_400() {
    ProblemDetail problem = handler.handleLimit(new SimulationLimitExceededException("too big"));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(problem.getTitle()).isEqualTo("Simulation limit exceeded");
    assertThat(problem.getDetail()).isEqualTo("too big");
  }

  @Test
  void maps_illegal_argument_to_400() {
    ProblemDetail problem = handler.handleIllegalArgument(new IllegalArgumentException("bad"));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(problem.getTitle()).isEqualTo("Invalid simulation request");
    assertThat(problem.getDetail()).isEqualTo("bad");
  }
}
