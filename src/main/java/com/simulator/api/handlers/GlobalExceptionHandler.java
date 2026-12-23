package com.simulator.api.handlers;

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
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

  @ExceptionHandler(SimulationNotFoundException.class)
  ProblemDetail handleNotFound(SimulationNotFoundException exception) {
    return problem(HttpStatus.NOT_FOUND, "Simulation not found", exception.getMessage());
  }

  @ExceptionHandler(SimulationLimitExceededException.class)
  ProblemDetail handleLimit(SimulationLimitExceededException exception) {
    return problem(HttpStatus.BAD_REQUEST, "Simulation limit exceeded", exception.getMessage());
  }

  @ExceptionHandler(IllegalArgumentException.class)
  ProblemDetail handleIllegalArgument(IllegalArgumentException exception) {
    return problem(HttpStatus.BAD_REQUEST, "Invalid simulation request", exception.getMessage());
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ProblemDetail handleValidation(MethodArgumentNotValidException exception) {
    ProblemDetail problem =
        problem(HttpStatus.BAD_REQUEST, "Validation failed", "Request body is invalid");
    List<String> errors =
        exception.getBindingResult().getFieldErrors().stream()
            .map(error -> "%s %s".formatted(error.getField(), error.getDefaultMessage()))
            .toList();
    problem.setProperty("errors", errors);
    return problem;
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  ProblemDetail handleUnreadable(HttpMessageNotReadableException exception) {
    return problem(HttpStatus.BAD_REQUEST, "Malformed request body", "Request body is unreadable");
  }

  @ExceptionHandler(InvalidStrategyParameterException.class)
  ProblemDetail handleInvalidStrategyParameter(InvalidStrategyParameterException exception) {
    ProblemDetail problem =
        problem(
            HttpStatus.BAD_REQUEST, "Parámetros de estrategia no válidos", exception.getMessage());
    problem.setProperty("parameter", exception.parameter());
    return problem;
  }

  @ExceptionHandler(UnknownStrategyException.class)
  ProblemDetail handleUnknownStrategy(UnknownStrategyException exception) {
    return problem(HttpStatus.BAD_REQUEST, "Estrategia desconocida", exception.getMessage());
  }

  @ExceptionHandler(UnknownPriceModelException.class)
  ProblemDetail handleUnknownPriceModel(UnknownPriceModelException exception) {
    return problem(HttpStatus.BAD_REQUEST, "Modelo desconocido", exception.getMessage());
  }

  @ExceptionHandler(ScenarioNotFoundException.class)
  ProblemDetail handleScenarioNotFound(ScenarioNotFoundException exception) {
    return problem(HttpStatus.NOT_FOUND, "Escenario no encontrado", exception.getMessage());
  }

  @ExceptionHandler(InvalidTickerImportException.class)
  ProblemDetail handleInvalidTickerImport(InvalidTickerImportException exception) {
    ProblemDetail problem =
        problem(HttpStatus.BAD_REQUEST, "Importación no válida", exception.getMessage());
    problem.setProperty("parameter", exception.field());
    return problem;
  }

  @ExceptionHandler(UnknownTickerException.class)
  ProblemDetail handleUnknownTicker(UnknownTickerException exception) {
    ProblemDetail problem =
        problem(
            HttpStatus.BAD_REQUEST,
            "Ticker desconocido",
            "No existe el ticker «%s» en Twelve Data".formatted(exception.symbol()));
    problem.setProperty("parameter", "ticker");
    return problem;
  }

  @ExceptionHandler(TickerNotInPlanException.class)
  ProblemDetail handleTickerNotInPlan(TickerNotInPlanException exception) {
    ProblemDetail problem =
        problem(
            HttpStatus.BAD_REQUEST,
            "Ticker fuera del plan",
            "Tu plan de Twelve Data no incluye el ticker «%s».".formatted(exception.symbol()));
    problem.setProperty("parameter", "ticker");
    return problem;
  }

  @ExceptionHandler(MarketDataNotConfiguredException.class)
  ProblemDetail handleMarketDataNotConfigured(MarketDataNotConfiguredException exception) {
    return problem(
        HttpStatus.SERVICE_UNAVAILABLE,
        "Twelve Data sin configurar",
        "Falta configurar la clave de Twelve Data (TWELVEDATA_API_KEY).");
  }

  @ExceptionHandler(MarketDataRateLimitedException.class)
  ProblemDetail handleMarketDataRateLimited(MarketDataRateLimitedException exception) {
    return problem(
        HttpStatus.TOO_MANY_REQUESTS,
        "Twelve Data limita las peticiones",
        "Twelve Data está limitando las peticiones. Espera un minuto y vuelve a intentarlo.");
  }

  @ExceptionHandler(MarketDataUnavailableException.class)
  ProblemDetail handleMarketDataUnavailable(MarketDataUnavailableException exception) {
    return problem(
        HttpStatus.BAD_GATEWAY,
        "Twelve Data no disponible",
        "No se pudo conectar con Twelve Data. Inténtalo de nuevo.");
  }

  @ExceptionHandler(InvalidOptionChainRequestException.class)
  ProblemDetail handleInvalidOptionChainRequest(InvalidOptionChainRequestException exception) {
    ProblemDetail problem =
        problem(HttpStatus.BAD_REQUEST, "Cadena de opciones no disponible", exception.getMessage());
    problem.setProperty("parameter", exception.parameter());
    return problem;
  }

  @ExceptionHandler(InvalidOptionParametersException.class)
  ProblemDetail handleInvalidOptionParameters(InvalidOptionParametersException exception) {
    return problem(
        HttpStatus.BAD_REQUEST, "Parámetros de opción no válidos", exception.getMessage());
  }

  @ExceptionHandler(ScheduledEventNotFoundException.class)
  ProblemDetail handleScheduledEventNotFound(ScheduledEventNotFoundException exception) {
    return problem(HttpStatus.NOT_FOUND, "Evento no encontrado", exception.getMessage());
  }

  @ExceptionHandler(InvalidScheduledEventException.class)
  ProblemDetail handleInvalidScheduledEvent(InvalidScheduledEventException exception) {
    ProblemDetail problem =
        problem(HttpStatus.BAD_REQUEST, "Evento no válido", exception.getMessage());
    problem.setProperty("parameter", exception.field());
    return problem;
  }

  @ExceptionHandler(InvalidForecastRequestException.class)
  ProblemDetail handleInvalidForecastRequest(InvalidForecastRequestException exception) {
    ProblemDetail problem =
        problem(HttpStatus.BAD_REQUEST, "Predicción no disponible", exception.getMessage());
    problem.setProperty("parameter", exception.parameter());
    return problem;
  }

  @ExceptionHandler(EstimationFailedException.class)
  ProblemDetail handleEstimationFailed(EstimationFailedException exception) {
    ProblemDetail problem =
        problem(
            HttpStatus.UNPROCESSABLE_CONTENT, "La estimación no converge", exception.getMessage());
    problem.setProperty("parameter", "model");
    return problem;
  }

  private static ProblemDetail problem(HttpStatus status, String title, String detail) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setTitle(title);
    return problem;
  }
}
