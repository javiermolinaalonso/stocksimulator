package com.simulator.api.handlers;

import static org.assertj.core.api.Assertions.assertThat;

import com.simulator.domain.engine.UnknownPriceModelException;
import com.simulator.domain.estimation.EstimationFailedException;
import com.simulator.domain.event.InvalidScheduledEventException;
import com.simulator.domain.market.MarketDataNotConfiguredException;
import com.simulator.domain.market.MarketDataRateLimitedException;
import com.simulator.domain.market.MarketDataUnavailableException;
import com.simulator.domain.market.TickerNotInPlanException;
import com.simulator.domain.market.UnknownTickerException;
import com.simulator.domain.option.InvalidOptionParametersException;
import com.simulator.domain.strategy.InvalidStrategyParameterException;
import com.simulator.service.exceptions.InvalidForecastRequestException;
import com.simulator.service.exceptions.InvalidOptionChainRequestException;
import com.simulator.service.exceptions.InvalidTickerImportException;
import com.simulator.service.exceptions.ScenarioNotFoundException;
import com.simulator.service.exceptions.ScheduledEventNotFoundException;
import com.simulator.service.exceptions.SimulationLimitExceededException;
import com.simulator.service.exceptions.SimulationNotFoundException;
import com.simulator.service.exceptions.UnknownStrategyException;
import com.simulator.support.TestSimulations;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

class GlobalExceptionHandlerTest {

  private static final String SECRET = "secret-xyz";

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
  void maps_unknown_price_model_to_400() {
    ProblemDetail problem = handler.handleUnknownPriceModel(new UnknownPriceModelException("foo"));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(problem.getTitle()).isEqualTo("Modelo desconocido");
    assertThat(problem.getDetail()).isEqualTo("No existe el modelo «foo»");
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
    assertThat(problem.getDetail()).isEqualTo("No existe el ticker «ZZZZ» en Twelve Data");
    assertThat(problem.getProperties()).containsEntry("parameter", "ticker");
  }

  @Test
  void maps_ticker_not_in_plan_to_400_with_ticker_parameter() {
    ProblemDetail problem = handler.handleTickerNotInPlan(new TickerNotInPlanException("SAN"));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(problem.getTitle()).isEqualTo("Ticker fuera del plan");
    assertThat(problem.getDetail()).isEqualTo("Tu plan de Twelve Data no incluye el ticker «SAN».");
    assertThat(problem.getProperties()).containsEntry("parameter", "ticker");
  }

  @Test
  void maps_unavailable_market_data_to_502_without_parameter() {
    ProblemDetail problem =
        handler.handleMarketDataUnavailable(
            new MarketDataUnavailableException("HTTP 500", new RuntimeException("server error")));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY.value());
    assertThat(problem.getTitle()).isEqualTo("Twelve Data no disponible");
    assertThat(problem.getDetail())
        .isEqualTo("No se pudo conectar con Twelve Data. Inténtalo de nuevo.");
    assertHasNoParameter(problem);
  }

  @Test
  void maps_missing_api_key_to_503_without_parameter() {
    ProblemDetail problem =
        handler.handleMarketDataNotConfigured(
            new MarketDataNotConfiguredException("missing api key"));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE.value());
    assertThat(problem.getTitle()).isEqualTo("Twelve Data sin configurar");
    assertThat(problem.getDetail())
        .isEqualTo("Falta configurar la clave de Twelve Data (TWELVEDATA_API_KEY).");
    assertHasNoParameter(problem);
  }

  @Test
  void maps_rate_limited_market_data_to_429_without_parameter() {
    ProblemDetail problem =
        handler.handleMarketDataRateLimited(new MarketDataRateLimitedException("code 429"));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS.value());
    assertThat(problem.getTitle()).isEqualTo("Twelve Data limita las peticiones");
    assertThat(problem.getDetail())
        .isEqualTo(
            "Twelve Data está limitando las peticiones. Espera un minuto y vuelve a intentarlo.");
    assertHasNoParameter(problem);
  }

  @Test
  void maps_invalid_option_chain_request_to_400_with_parameter() {
    ProblemDetail problem =
        handler.handleInvalidOptionChainRequest(
            new InvalidOptionChainRequestException("session", "2026-03-07 no es una sesión"));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(problem.getTitle()).isEqualTo("Cadena de opciones no disponible");
    assertThat(problem.getDetail()).isEqualTo("2026-03-07 no es una sesión");
    assertThat(problem.getProperties()).containsEntry("parameter", "session");
  }

  @Test
  void maps_invalid_option_parameters_to_400_without_parameter() {
    ProblemDetail problem =
        handler.handleInvalidOptionParameters(
            new InvalidOptionParametersException("El vencimiento 2026-03-07 no está listado"));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(problem.getTitle()).isEqualTo("Parámetros de opción no válidos");
    assertThat(problem.getDetail()).isEqualTo("El vencimiento 2026-03-07 no está listado");
    assertHasNoParameter(problem);
  }

  @Test
  void maps_scheduled_event_not_found_to_404() {
    UUID eventId = UUID.fromString("00000000-0000-0000-0000-000000000077");
    ScheduledEventNotFoundException exception = new ScheduledEventNotFoundException(eventId);

    ProblemDetail problem = handler.handleScheduledEventNotFound(exception);

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
    assertThat(problem.getTitle()).isEqualTo("Evento no encontrado");
    assertThat(problem.getDetail()).isEqualTo(exception.getMessage());
    assertThat(problem.getDetail()).contains(eventId.toString());
  }

  @Test
  void maps_invalid_scheduled_event_to_400_with_parameter() {
    ProblemDetail problem =
        handler.handleInvalidScheduledEvent(
            new InvalidScheduledEventException("expectedMove", "El salto esperado no es válido"));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(problem.getTitle()).isEqualTo("Evento no válido");
    assertThat(problem.getDetail()).isEqualTo("El salto esperado no es válido");
    assertThat(problem.getProperties()).containsEntry("parameter", "expectedMove");
  }

  @Test
  void maps_invalid_forecast_request_to_400_with_parameter() {
    ProblemDetail problem =
        handler.handleInvalidForecastRequest(
            new InvalidForecastRequestException("horizon", "El horizonte no es válido"));

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST.value());
    assertThat(problem.getTitle()).isEqualTo("Predicción no disponible");
    assertThat(problem.getDetail()).isEqualTo("El horizonte no es válido");
    assertThat(problem.getProperties()).containsEntry("parameter", "horizon");
  }

  @Test
  void maps_failed_estimation_to_422_on_the_model_parameter() {
    EstimationFailedException exception = new EstimationFailedException();

    ProblemDetail problem = handler.handleEstimationFailed(exception);

    assertThat(problem.getStatus()).isEqualTo(422);
    assertThat(problem.getTitle()).isEqualTo("La estimación no converge");
    assertThat(problem.getDetail()).isEqualTo(exception.getMessage());
    assertThat(problem.getProperties()).containsEntry("parameter", "model");
  }

  static Stream<Named<Function<GlobalExceptionHandler, ProblemDetail>>> marketErrorsWithReason() {
    return Stream.of(
        Named.of(
            "not configured",
            handler ->
                handler.handleMarketDataNotConfigured(
                    new MarketDataNotConfiguredException(SECRET))),
        Named.of(
            "rate limited",
            handler ->
                handler.handleMarketDataRateLimited(new MarketDataRateLimitedException(SECRET))),
        Named.of(
            "unavailable",
            handler ->
                handler.handleMarketDataUnavailable(
                    new MarketDataUnavailableException(SECRET, new RuntimeException(SECRET)))));
  }

  @ParameterizedTest
  @MethodSource("marketErrorsWithReason")
  void market_errors_never_expose_their_internal_reason(
      Function<GlobalExceptionHandler, ProblemDetail> handle) {
    ProblemDetail problem = handle.apply(handler);

    assertThat(problem.getDetail()).doesNotContain(SECRET);
    assertThat(problem.getTitle()).doesNotContain(SECRET);
    Map<String, Object> properties =
        problem.getProperties() == null ? Map.of() : problem.getProperties();
    assertThat(properties.values())
        .allSatisfy(value -> assertThat(String.valueOf(value)).doesNotContain(SECRET));
  }

  // ProblemDetail devuelve null cuando no tiene propiedades; las dos formas valen.
  private static void assertHasNoParameter(ProblemDetail problem) {
    assertThat(problem.getProperties())
        .satisfiesAnyOf(
            properties -> assertThat(properties).isNull(),
            properties -> assertThat(properties).doesNotContainKey("parameter"));
  }
}
