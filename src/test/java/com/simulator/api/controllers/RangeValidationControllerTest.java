package com.simulator.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@Import(OfflineMarketData.class)
class RangeValidationControllerTest {

  private static final String PATH = "/api/v1/simulations/{id}/paths/{pathIndex}/forecast";
  private static final String VALIDATION = PATH + "/validation";
  private static final String UNKNOWN_ID = "00000000-0000-0000-0000-000000000099";
  private static final String TITLE = "Predicción no disponible";
  private static final String GBM = "gbm";
  private static final String GARCH = "gjr-garch-t";
  private static final int DAYS = 300;
  // Primer corte usado con GARCH: tiene de sobra las 252 sesiones de historia.
  private static final int CUT = 259;

  @Autowired private MockMvc mockMvc;
  @Autowired private SimulationService simulations;

  private SimulationResult simulation;

  @BeforeEach
  void createSimulation() {
    simulation = simulations.simulate(TestSimulations.config(2, DAYS));
  }

  private List<Candle> candles() {
    return simulation.paths().get(1).candles();
  }

  private String date(int sessionIndex) {
    return candles().get(sessionIndex).date().toString();
  }

  private SimulationResult store(long idSequence, String symbol, List<Candle> candles) {
    return simulations.storeImported(
        TestMarketData.imported(TestMarketData.id(idSequence), symbol, candles));
  }

  private static MockHttpServletRequestBuilder validationRequest(
      Object id, int pathIndex, String from, String to) {
    return get(VALIDATION, id, pathIndex).param("from", from).param("to", to);
  }

  private ResultActions validate(
      Object id, int pathIndex, String from, String to, String model, int horizon)
      throws Exception {
    return mockMvc.perform(
        validationRequest(id, pathIndex, from, to)
            .param("model", model)
            .param("horizon", String.valueOf(horizon)));
  }

  private ResultActions validate(int firstCut, int lastCut, String model, int horizon)
      throws Exception {
    return validate(simulation.id(), 1, date(firstCut), date(lastCut), model, horizon);
  }

  private static String bodyOf(ResultActions result) throws Exception {
    return result.andReturn().getResponse().getContentAsString();
  }

  private static String okBody(ResultActions result) throws Exception {
    return bodyOf(
        result
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON)));
  }

  private static ResultActions expectProblem(ResultActions result, int status, String title)
      throws Exception {
    return result
        .andExpect(status().is(status))
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(title));
  }

  private static ResultActions expectBadRequest(ResultActions result, String parameter)
      throws Exception {
    return expectProblem(result, 400, TITLE).andExpect(jsonPath("$.parameter").value(parameter));
  }

  private static int count(String body, String path) {
    return JsonPath.<Integer>read(body, path);
  }

  private static double number(String body, String path) {
    return JsonPath.<Number>read(body, path).doubleValue();
  }

  private static <T> List<T> list(String body, String path) {
    return JsonPath.read(body, path);
  }

  private static int sum(List<Integer> values) {
    return values.stream().mapToInt(Integer::intValue).sum();
  }

  @Test
  void returns_the_validation_of_a_period() throws Exception {
    int first = 100;
    int last = 119;
    int horizon = 10;
    int cuts = last - first + 1;

    String body =
        okBody(
            validate(first, last, GBM, horizon)
                .andExpect(jsonPath("$.simulationId").value(simulation.id().toString()))
                .andExpect(jsonPath("$.ticker").value(simulation.config().ticker()))
                .andExpect(jsonPath("$.pathIndex").value(1))
                .andExpect(jsonPath("$.from").value(date(first)))
                .andExpect(jsonPath("$.to").value(date(last)))
                .andExpect(jsonPath("$.model").value(GBM))
                .andExpect(jsonPath("$.horizon").value(horizon))
                .andExpect(jsonPath("$.evaluated").value(cuts))
                .andExpect(jsonPath("$.excluded.insufficientHistory").value(0))
                .andExpect(jsonPath("$.excluded.insufficientFuture").value(0))
                .andExpect(jsonPath("$.excluded.estimationFailed").value(0)));

    assertThat(list(body, "$.days[*].date"))
        .containsExactlyElementsOf(
            IntStream.rangeClosed(first, last).mapToObj(this::date).toList());
    for (int i = 0; i < cuts; i++) {
      String day = "$.days[" + i + "]";
      assertThat(JsonPath.<String>read(body, day + ".expiry")).isEqualTo(date(first + i + horizon));
      // La respuesta redondea los precios a 4 decimales.
      assertThat(number(body, day + ".close"))
          .isCloseTo(candles().get(first + i).close(), within(1e-4));
      assertThat(number(body, day + ".finalClose"))
          .isCloseTo(candles().get(first + i + horizon).close(), within(1e-4));
    }

    assertThat(count(body, "$.summary.cases")).isEqualTo(cuts);
    List<Integer> shares =
        Stream.of("insideInner", "outerOnly", "below", "above")
            .map(share -> count(body, "$.summary." + share + ".count"))
            .toList();
    assertThat(sum(shares)).isEqualTo(cuts);
    List<String> positions = list(body, "$.days[*].position");
    assertThat(
            Stream.of("INSIDE_INNER", "OUTER_ONLY", "BELOW", "ABOVE")
                .map(position -> (int) positions.stream().filter(position::equals).count())
                .toList())
        .isEqualTo(shares);
    assertThat(sum(list(body, "$.byYear[*].summary.cases"))).isEqualTo(cuts);
    assertThat(sum(list(body, "$.byVolatility[*].summary.cases"))).isEqualTo(cuts);
  }

  @Test
  void uses_garch_14_sessions_and_50_90_by_default() throws Exception {
    String from = date(CUT);
    String to = date(CUT + 1);

    String body = okBody(mockMvc.perform(validationRequest(simulation.id(), 1, from, to)));

    assertThat(JsonPath.<String>read(body, "$.model")).isEqualTo(GARCH);
    assertThat(count(body, "$.horizon")).isEqualTo(14);
    assertThat(count(body, "$.inner")).isEqualTo(50);
    assertThat(count(body, "$.outer")).isEqualTo(90);
    assertThat(body)
        .isEqualTo(
            okBody(
                mockMvc.perform(
                    validationRequest(simulation.id(), 1, from, to)
                        .param("model", GARCH)
                        .param("horizon", "14")
                        .param("inner", "50")
                        .param("outer", "90"))));
  }

  @Test
  void uses_the_requested_intervals() throws Exception {
    String body =
        okBody(
            mockMvc.perform(
                validationRequest(simulation.id(), 1, date(100), date(100))
                    .param("model", GBM)
                    .param("inner", "30")
                    .param("outer", "80")));

    assertThat(count(body, "$.inner")).isEqualTo(30);
    assertThat(count(body, "$.outer")).isEqualTo(80);
    assertThat(number(body, "$.summary.insideInner.expectedPercent")).isEqualTo(30.0);
    assertThat(number(body, "$.summary.outerOnly.expectedPercent")).isEqualTo(50.0);
  }

  @ParameterizedTest
  @CsvSource({"gbm, 100, 20", "gjr-garch-t, 259, 14"})
  void bands_match_the_forecast_endpoint(String model, int cut, int horizon) throws Exception {
    String forecast =
        okBody(
            mockMvc.perform(
                get(PATH, simulation.id(), 1)
                    .param("session", date(cut))
                    .param("model", model)
                    .param("horizon", String.valueOf(horizon))));

    String body = okBody(validate(cut, cut, model, horizon));

    String last = "$.steps[" + (horizon - 1) + "].price.";
    assertThat(JsonPath.<String>read(body, "$.days[0].expiry"))
        .isEqualTo(JsonPath.<String>read(forecast, "$.steps[" + (horizon - 1) + "].date"));
    assertThat(number(body, "$.days[0].innerLower")).isEqualTo(number(forecast, last + "p25"));
    assertThat(number(body, "$.days[0].innerUpper")).isEqualTo(number(forecast, last + "p75"));
    assertThat(number(body, "$.days[0].outerLower")).isEqualTo(number(forecast, last + "p5"));
    assertThat(number(body, "$.days[0].outerUpper")).isEqualTo(number(forecast, last + "p95"));
  }

  @ParameterizedTest
  @CsvSource({"gbm, 100", "gjr-garch-t, 259"})
  void same_request_same_body(String model, int cut) throws Exception {
    String first = okBody(validate(cut, cut + 2, model, 14));

    okBody(validate(simulation.id(), 0, date(cut + 5), date(cut + 5), GBM, 5));

    assertThat(okBody(validate(cut, cut + 2, model, 14))).isEqualTo(first);
  }

  @Test
  void imported_ticker_returns_the_same_format() throws Exception {
    SimulationResult imported = store(3470, "RVALREAL", candles());
    String simulated = okBody(validate(CUT, CUT + 1, GARCH, 14));

    String body = okBody(validate(imported.id(), 0, date(CUT), date(CUT + 1), GARCH, 14));

    assertThat(JsonPath.<String>read(body, "$.simulationId")).isEqualTo(imported.id().toString());
    assertThat(JsonPath.<String>read(body, "$.ticker")).isEqualTo("RVALREAL");
    assertThat(count(body, "$.pathIndex")).isZero();
    assertThat(count(body, "$.evaluated")).isEqualTo(2);
    for (String node : List.of("$", "$.excluded", "$.summary", "$.days[0]")) {
      assertThat(JsonPath.<Map<String, Object>>read(body, node).keySet())
          .containsExactlyElementsOf(JsonPath.<Map<String, Object>>read(simulated, node).keySet());
    }
  }

  @Test
  void reports_excluded_days() throws Exception {
    int horizon = 14;
    // El Browniano necesita 60 sesiones, corte inclusive.
    int withoutHistory = 59;

    String body = okBody(validate(0, DAYS - 1, GBM, horizon));

    assertThat(count(body, "$.excluded.insufficientHistory")).isEqualTo(withoutHistory);
    assertThat(count(body, "$.excluded.insufficientFuture")).isEqualTo(horizon);
    assertThat(count(body, "$.excluded.estimationFailed")).isZero();
    assertThat(count(body, "$.evaluated")).isEqualTo(DAYS - withoutHistory - horizon);
    assertThat(JsonPath.<String>read(body, "$.days[0].date")).isEqualTo(date(withoutHistory));
  }

  @ParameterizedTest
  @CsvSource({"gbm, 60", "gjr-garch-t, 252"})
  void a_period_without_evaluable_days_is_400(String model, String minimum) throws Exception {
    expectBadRequest(validate(0, 39, model, 14), "from")
        .andExpect(jsonPath("$.detail").value(containsString("No se puede evaluar ningún día")))
        .andExpect(jsonPath("$.detail").value(containsString(minimum)))
        .andExpect(jsonPath("$.days").doesNotExist());
  }

  // Sin dispersión ninguna estimación converge: cada día se excluye y no hay 422.
  @Test
  void a_period_where_every_estimation_fails_is_400() throws Exception {
    List<Candle> flat = TestCandles.flat(260, 100.0);
    SimulationResult imported = store(3471, "RVALFLAT", flat);

    expectBadRequest(
            validate(
                imported.id(),
                0,
                flat.get(251).date().toString(),
                flat.get(253).date().toString(),
                GARCH,
                1),
            "from")
        .andExpect(jsonPath("$.detail").value(containsString("no se pudo estimar")));
  }

  @Test
  void a_period_without_sessions_is_400() throws Exception {
    String from = LocalDate.parse(date(DAYS - 1)).plusDays(1).toString();

    expectBadRequest(validate(simulation.id(), 1, from, from, GBM, 14), "from")
        .andExpect(jsonPath("$.detail").value(containsString(date(DAYS - 1))));
  }

  @Test
  void rejects_an_inverted_period() throws Exception {
    expectBadRequest(validate(101, 100, GBM, 14), "from");
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 61})
  void rejects_a_horizon_outside_the_range(int horizon) throws Exception {
    expectBadRequest(validate(100, 101, GBM, horizon), "horizon")
        .andExpect(jsonPath("$.detail").value(containsString("60")));
  }

  @ParameterizedTest
  @CsvSource({"0, 90, inner", "50, 100, outer", "90, 50, inner", "50, 50, inner"})
  void rejects_invalid_intervals(String inner, String outer, String parameter) throws Exception {
    expectBadRequest(
        mockMvc.perform(
            validationRequest(simulation.id(), 1, date(100), date(101))
                .param("model", GBM)
                .param("inner", inner)
                .param("outer", outer)),
        parameter);
  }

  @Test
  void rejects_an_unknown_model() throws Exception {
    expectProblem(validate(100, 101, "foo", 14), 400, "Modelo desconocido")
        .andExpect(jsonPath("$.detail").value(containsString("foo")));
  }

  @ParameterizedTest
  @CsvSource(
      nullValues = "none",
      value = {"none, 2026-06-01", "2026-06-01, none", "foo, 2026-06-01", "2026-06-01, 01/07/2026"})
  void missing_or_malformed_dates_are_400(String from, String to) throws Exception {
    MockHttpServletRequestBuilder request = get(VALIDATION, simulation.id(), 1);
    if (from != null) {
      request.param("from", from);
    }
    if (to != null) {
      request.param("to", to);
    }

    mockMvc.perform(request).andExpect(status().isBadRequest());
  }

  @Test
  void unknown_simulation_is_404() throws Exception {
    expectProblem(
        validate(UNKNOWN_ID, 1, date(100), date(101), GBM, 14), 404, "Simulation not found");
  }

  @Test
  void unknown_path_is_404() throws Exception {
    expectProblem(
        validate(simulation.id(), 2, date(100), date(101), GBM, 14),
        404,
        "Escenario no encontrado");
  }

  @Test
  void does_not_store_the_validation() throws Exception {
    String listBefore = okBody(mockMvc.perform(get("/api/v1/simulations")));

    okBody(validate(100, 101, GBM, 14));

    assertThat(okBody(mockMvc.perform(get("/api/v1/simulations")))).isEqualTo(listBefore);
  }
}
