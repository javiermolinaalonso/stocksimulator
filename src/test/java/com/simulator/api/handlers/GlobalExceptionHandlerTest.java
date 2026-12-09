package com.simulator.api.handlers;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.market.MarketDataUnavailableException;
import com.simulator.domain.market.UnknownTickerException;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.service.exceptions.InvalidTickerImportException;
import com.simulator.service.exceptions.ScenarioNotFoundException;
import com.simulator.service.exceptions.SimulationLimitExceededException;
import com.simulator.service.exceptions.SimulationNotFoundException;
import com.simulator.service.exceptions.UnknownStrategyException;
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

  @Test
  void maps_invalid_strategy_parameter_to_400_with_parameter() {
    ProblemDetail problem =
        handler.handleInvalidStrategyParameter(
            new InvalidStrategyParameterException(
                "shortWindow", "La ventana corta debe ser menor que la larga"));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(problem.getTitle()).isEqualTo("Parámetros de estrategia no válidos");
    assertThat(problem.getDetail()).isEqualTo("La ventana corta debe ser menor que la larga");
    assertThat(problem.getProperties()).containsEntry("parameter", "shortWindow");
  }

  @Test
  void maps_unknown_strategy_to_400() {
    ProblemDetail problem = handler.handleUnknownStrategy(new UnknownStrategyException("foo"));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(problem.getTitle()).isEqualTo("Estrategia desconocida");
    assertThat(problem.getDetail()).isEqualTo("No existe la estrategia «foo»");
  }

  @Test
  void maps_scenario_not_found_to_404() {
    ProblemDetail problem = handler.handleScenarioNotFound(new ScenarioNotFoundException(2));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
    assertThat(problem.getTitle()).isEqualTo("Escenario no encontrado");
    assertThat(problem.getDetail()).isEqualTo("No existe el escenario 3 de este activo");
  }

  @Test
  void maps_invalid_ticker_import_to_400_with_parameter() {
    ProblemDetail problem =
        handler.handleInvalidTickerImport(
            new InvalidTickerImportException(
                "to", "La fecha «hasta» debe ser posterior a «desde»."));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(problem.getTitle()).isEqualTo("Importación no válida");
    assertThat(problem.getDetail()).isEqualTo("La fecha «hasta» debe ser posterior a «desde».");
    assertThat(problem.getProperties()).containsEntry("parameter", "to");
  }

  @Test
  void maps_unknown_ticker_to_400_with_ticker_parameter() {
    ProblemDetail problem = handler.handleUnknownTicker(new UnknownTickerException("ZZZZ"));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(problem.getTitle()).isEqualTo("Ticker desconocido");
    assertThat(problem.getDetail()).isEqualTo("No existe el ticker «ZZZZ» en Yahoo Finance");
    assertThat(problem.getProperties()).containsEntry("parameter", "ticker");
  }

  @Test
  void maps_unavailable_market_data_to_502_without_parameter() {
    ProblemDetail problem =
        handler.handleMarketDataUnavailable(
            new MarketDataUnavailableException("HTTP 429", new RuntimeException("rate limited")));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY.value());
    assertThat(problem.getTitle()).isEqualTo("Yahoo Finance no disponible");
    assertThat(problem.getDetail())
        .isEqualTo("No se pudo conectar con Yahoo Finance. Inténtalo de nuevo.");
    // ProblemDetail devuelve null cuando no tiene propiedades; las dos formas valen.
    assertThat(problem.getProperties())
        .satisfiesAnyOf(
            properties -> assertThat(properties).isNull(),
            properties -> assertThat(properties).doesNotContainKey("parameter"));
  }
}
