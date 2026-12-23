package com.simulator.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationResult;
import com.simulator.service.SimulationService;
import com.simulator.support.OfflineMarketData;
import com.simulator.support.TestCandles;
import com.simulator.support.TestMarketData;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@Import(OfflineMarketData.class)
class ForecastControllerTest {

  private static final String SIMULATIONS = "/api/v1/simulations";
  private static final String FORECAST = "/api/v1/simulations/{id}/paths/{pathIndex}/forecast";
  private static final String UNKNOWN_ID = "00000000-0000-0000-0000-000000000099";
  private static final String TITLE = "Predicción no disponible";
  private static final String GBM = "gbm";
  private static final String GARCH = "gjr-garch-t";
  private static final String SATURDAY = "2026-03-07";
  private static final String[] PERCENTILES = {"p5", "p25", "p50", "p75", "p95"};
  private static final List<String> GBM_PARAMETERS = List.of("annualDrift", "annualVolatility");
  private static final List<String> GARCH_PARAMETERS =
      List.of("annualDrift", "longRunVolatility", "alpha", "beta", "gamma", "degreesOfFreedom");

  @Autowired private MockMvc mockMvc;
  @Autowired private SimulationService simulations;

  private String simulationId;
  private String simulationBody;

  @BeforeEach
  void createSimulation() throws Exception {
    String request =
        """
        {"ticker":"FCST","startDate":"2026-01-02","days":300,"paths":2,"seed":42,\
        "initialPrice":100.0,"model":{"modelId":"gbm",\
        "parameters":{"annualDrift":"0.08","annualVolatility":"0.30"}}}
        """;
    simulationId =
        JsonPath.read(
            bodyOf(
                mockMvc
                    .perform(post(SIMULATIONS).contentType(APPLICATION_JSON).content(request))
                    .andExpect(status().isCreated())),
            "$.id");
    simulationBody =
        bodyOf(
            mockMvc.perform(get(SIMULATIONS + "/{id}", simulationId)).andExpect(status().isOk()));
  }

  private String candleDate(int pathIndex, int candleIndex) {
    return JsonPath.read(
        simulationBody, "$.paths[" + pathIndex + "].candles[" + candleIndex + "].date");
  }

  private List<Candle> candlesOfPath(int pathIndex) {
    return simulations.findById(UUID.fromString(simulationId)).paths().get(pathIndex).candles();
  }

  private SimulationResult store(long idSequence, String symbol, List<Candle> candles) {
    return simulations.storeImported(
        TestMarketData.imported(TestMarketData.id(idSequence), symbol, candles));
  }

  private ResultActions forecast(
      String id, int pathIndex, String session, String model, int horizon) throws Exception {
    return mockMvc.perform(
        get(FORECAST, id, pathIndex)
            .param("session", session)
            .param("model", model)
            .param("horizon", String.valueOf(horizon)));
  }

  private ResultActions forecast(String session, String model, int horizon) throws Exception {
    return forecast(simulationId, 1, session, model, horizon);
  }

  private static String okBody(ResultActions result) throws Exception {
    return bodyOf(
        result
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON)));
  }

  private static String bodyOf(ResultActions result) throws Exception {
    return result.andReturn().getResponse().getContentAsString();
  }

  private static ResultActions expectBadRequest(ResultActions result, String parameter)
      throws Exception {
    return result
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(TITLE))
        .andExpect(jsonPath("$.parameter").value(parameter));
  }

  private static void assertParameters(String body, List<String> ids) {
    assertThat(JsonPath.<List<String>>read(body, "$.parameters[*].id"))
        .containsExactlyElementsOf(ids);
    assertThat(JsonPath.<List<String>>read(body, "$.parameters[*].unit"))
        .hasSize(ids.size())
        .isSubsetOf("FRACTION", "NUMBER");
    assertThat(JsonPath.<List<Number>>read(body, "$.parameters[*].value")).hasSize(ids.size());
  }

  private static void assertOrderedBands(String body, String field, int steps) {
    List<Map<String, Number>> bands = JsonPath.read(body, "$.steps[*]." + field);
    assertThat(bands)
        .hasSize(steps)
        .allSatisfy(band -> {
          assertThat(band).containsOnlyKeys(PERCENTILES);
          for (int i = 1; i < PERCENTILES.length; i++) {
            assertThat(band.get(PERCENTILES[i]).doubleValue())
                .isGreaterThanOrEqualTo(band.get(PERCENTILES[i - 1]).doubleValue());
          }
          assertThat(band.get("p5").doubleValue()).isPositive();
        });
  }

  @Test
  void returns_a_brownian_forecast() throws Exception {
    String session = candleDate(1, 100);

    String body =
        okBody(
            forecast(session, GBM, 20)
                .andExpect(jsonPath("$.simulationId").value(simulationId))
                .andExpect(
                    jsonPath("$.ticker").value(JsonPath.<String>read(simulationBody, "$.ticker")))
                .andExpect(jsonPath("$.pathIndex").value(1))
                .andExpect(jsonPath("$.session").value(session))
                .andExpect(jsonPath("$.model").value(GBM))
                .andExpect(jsonPath("$.horizon").value(20)));

    Number lastClose = JsonPath.read(body, "$.lastClose");
    // La respuesta redondea a 4 decimales.
    assertThat(lastClose.doubleValue()).isCloseTo(candlesOfPath(1).get(100).close(), within(1e-4));
    assertParameters(body, GBM_PARAMETERS);
    assertOrderedBands(body, "price", 20);
    assertOrderedBands(body, "volatility", 20);
    // El calendario de la simulación y el de la predicción son el mismo: solo saltan fines de
    // semana, así que las fechas predichas son las de las 20 velas siguientes.
    assertThat(JsonPath.<List<String>>read(body, "$.steps[*].date"))
        .containsExactlyElementsOf(
            candlesOfPath(1).subList(101, 121).stream()
                .map(Candle::date)
                .map(LocalDate::toString)
                .toList());
  }

  @Test
  void returns_a_garch_forecast() throws Exception {
    String body =
        okBody(
            forecast(candleDate(1, 260), GARCH, 5)
                .andExpect(jsonPath("$.model").value(GARCH))
                .andExpect(jsonPath("$.horizon").value(5)));

    assertParameters(body, GARCH_PARAMETERS);
    assertOrderedBands(body, "price", 5);
    assertOrderedBands(body, "volatility", 5);
  }

  @Test
  void model_and_horizon_default_to_brownian_and_20() throws Exception {
    String session = candleDate(1, 100);

    String body = okBody(mockMvc.perform(get(FORECAST, simulationId, 1).param("session", session)));

    assertThat(body).isEqualTo(okBody(forecast(session, GBM, 20)));
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 60})
  void accepts_the_horizon_limits(int horizon) throws Exception {
    String body = okBody(forecast(candleDate(1, 100), GBM, horizon));

    assertThat(JsonPath.<Integer>read(body, "$.horizon")).isEqualTo(horizon);
    assertThat(JsonPath.<List<Object>>read(body, "$.steps")).hasSize(horizon);
  }

  @ParameterizedTest
  @CsvSource({"gbm, 100", "gjr-garch-t, 260"})
  void same_request_same_body(String model, int candleIndex) throws Exception {
    String session = candleDate(1, candleIndex);
    String first = okBody(forecast(session, model, 20));

    okBody(forecast(candleDate(1, 270), model, 20));
    okBody(forecast(simulationId, 0, candleDate(0, 265), GBM, 5));

    assertThat(okBody(forecast(session, model, 20))).isEqualTo(first);
  }

  // Reimportar el mismo símbolo conserva el id y, con él, la semilla: si nada posterior al corte
  // influye, la respuesta con la serie entera y con la truncada es la misma.
  @ParameterizedTest
  @CsvSource({"gbm, 100, FCSTCUTG", "gjr-garch-t, 260, FCSTCUTH"})
  void ignores_candles_after_the_cut(String model, int cut, String symbol) throws Exception {
    List<Candle> candles = candlesOfPath(1);
    String session = candleDate(1, cut);
    SimulationResult full = store(3270, symbol, candles);
    String fromFull = okBody(forecast(full.id().toString(), 0, session, model, 20));

    SimulationResult truncated = store(3271, symbol, candles.subList(0, cut + 1));

    assertThat(truncated.id()).isEqualTo(full.id());
    assertThat(okBody(forecast(truncated.id().toString(), 0, session, model, 20)))
        .isEqualTo(fromFull);
  }

  @Test
  void imported_ticker_returns_the_same_format() throws Exception {
    SimulationResult imported = store(3272, "FCSTREAL", candlesOfPath(1));
    String session = candleDate(1, 260);

    String body =
        okBody(
            forecast(imported.id().toString(), 0, session, GARCH, 5)
                .andExpect(jsonPath("$.simulationId").value(imported.id().toString()))
                .andExpect(jsonPath("$.ticker").value("FCSTREAL"))
                .andExpect(jsonPath("$.pathIndex").value(0))
                .andExpect(jsonPath("$.session").value(session))
                .andExpect(jsonPath("$.lastClose").isNumber())
                .andExpect(jsonPath("$.model").value(GARCH))
                .andExpect(jsonPath("$.horizon").value(5)));

    assertParameters(body, GARCH_PARAMETERS);
    assertOrderedBands(body, "price", 5);
    assertOrderedBands(body, "volatility", 5);
  }

  // Mínimos de la feature: 60 velas para el Browniano y 252 para GARCH, corte inclusive.
  @ParameterizedTest
  @CsvSource({"gbm, 30, 60", "gbm, 58, 60", "gjr-garch-t, 100, 252", "gjr-garch-t, 250, 252"})
  void rejects_short_history(String model, int candleIndex, String minimum) throws Exception {
    expectBadRequest(forecast(candleDate(1, candleIndex), model, 20), "session")
        .andExpect(jsonPath("$.detail").value(containsString(minimum)));
  }

  @Test
  void accepts_the_first_session_with_enough_history() throws Exception {
    okBody(forecast(candleDate(1, 59), GBM, 20));
  }

  // 2026-01-04 es domingo; 2027-12-31 es posterior a la última de las 300 velas.
  @ParameterizedTest
  @ValueSource(strings = {SATURDAY, "2026-01-04", "2027-12-31"})
  void rejects_dates_that_are_not_sessions(String date) throws Exception {
    expectBadRequest(forecast(date, GBM, 20), "session")
        .andExpect(jsonPath("$.detail").value(containsString(date)));
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 61})
  void rejects_a_horizon_outside_the_range(int horizon) throws Exception {
    expectBadRequest(forecast(candleDate(1, 100), GBM, horizon), "horizon")
        .andExpect(jsonPath("$.detail").value(containsString("60")));
  }

  @Test
  void rejects_an_unknown_model() throws Exception {
    forecast(candleDate(1, 100), "foo", 20)
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Modelo desconocido"))
        .andExpect(jsonPath("$.detail").value(containsString("foo")));
  }

  @Test
  void missing_or_malformed_session_is_400() throws Exception {
    mockMvc.perform(get(FORECAST, simulationId, 1)).andExpect(status().isBadRequest());
    forecast("foo", GBM, 20).andExpect(status().isBadRequest());
  }

  @Test
  void unknown_simulation_is_404() throws Exception {
    forecast(UNKNOWN_ID, 1, candleDate(1, 100), GBM, 20)
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Simulation not found"));
  }

  @Test
  void unknown_path_is_404() throws Exception {
    forecast(simulationId, 2, candleDate(1, 100), GBM, 20)
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Escenario no encontrado"));
  }

  // Sin dispersión en los rendimientos no hay máxima verosimilitud que encontrar.
  @Test
  void flat_prices_with_garch_are_422() throws Exception {
    List<Candle> flat = TestCandles.flat(260, 100.0);
    SimulationResult imported = store(3273, "FCSTFLAT", flat);

    forecast(imported.id().toString(), 0, flat.getLast().date().toString(), GARCH, 20)
        .andExpect(status().is(422))
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("La estimación no converge"))
        .andExpect(jsonPath("$.parameter").value("model"))
        .andExpect(jsonPath("$.detail").value(containsString("no converge")))
        .andExpect(jsonPath("$.steps").doesNotExist());
  }

  @Test
  void does_not_store_the_forecast() throws Exception {
    String listBefore = bodyOf(mockMvc.perform(get(SIMULATIONS)).andExpect(status().isOk()));

    okBody(forecast(candleDate(1, 100), GBM, 20));

    assertThat(bodyOf(mockMvc.perform(get(SIMULATIONS)).andExpect(status().isOk())))
        .isEqualTo(listBefore);
    assertThat(
            bodyOf(
                mockMvc
                    .perform(get(SIMULATIONS + "/{id}", simulationId))
                    .andExpect(status().isOk())))
        .isEqualTo(simulationBody);
  }
}
