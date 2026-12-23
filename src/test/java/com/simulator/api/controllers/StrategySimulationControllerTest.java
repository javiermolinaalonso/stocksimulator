package com.simulator.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.hamcrest.Matcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class StrategySimulationControllerTest {

  private static final String STRATEGY_SIMULATIONS = "/api/v1/strategy-simulations";
  private static final int PATHS = 5;
  private static final long SEED = 42L;
  private static final int DAYS = 60;
  private static final int SCENARIO = 3;

  private static final String STRATEGY =
      """
      {"strategyId":"ma-crossover","parameters":{},"initialCapital":10000,"commissionPercent":0}\
      """;

  private static final String MODEL_PARAMETERS =
      """
      "annualDrift":"0.08","annualVolatility":"0.25"\
      """;

  private static final String MODEL =
      "{\"modelId\":\"gbm\",\"parameters\":{" + MODEL_PARAMETERS + "}}";

  private static final String GJR_MODEL = "{\"modelId\":\"gjr-garch-t\",\"parameters\":{}}";

  private static final String ASSET_PREFIX =
      """
      "startDate":"2026-01-02","days":60,"paths":5,"seed":42,"initialPrice":100.0,\
      "model":\
      """;

  private static final String ASSET = ASSET_PREFIX + MODEL;

  private static final String BASE_REQUEST = strategyRequest(MODEL);

  private static String strategyRequest(String model) {
    return "{" + ASSET_PREFIX + model + ",\"strategy\":" + STRATEGY + "}";
  }

  private static final String INVALID_PARAMETERS = "Parámetros de estrategia no válidos";
  private static final String VALIDATION_FAILED = "Validation failed";
  private static final String LIMIT_EXCEEDED = "Simulation limit exceeded";

  @Autowired private MockMvc mockMvc;

  private ResultActions simulate(String request) throws Exception {
    return mockMvc.perform(
        post(STRATEGY_SIMULATIONS).contentType(APPLICATION_JSON).content(request));
  }

  private ResultActions scenario(int index, String request) throws Exception {
    return mockMvc.perform(
        post(STRATEGY_SIMULATIONS + "/scenarios/{index}", index)
            .contentType(APPLICATION_JSON)
            .content(request));
  }

  private String scenarioOk(int index) throws Exception {
    return scenarioOk(index, BASE_REQUEST);
  }

  private String scenarioOk(int index, String request) throws Exception {
    return bodyOf(scenario(index, request).andExpect(status().isOk()));
  }

  private String storeSimulation(String ticker, String model) throws Exception {
    return bodyOf(
        mockMvc
            .perform(
                post("/api/v1/simulations")
                    .contentType(APPLICATION_JSON)
                    .content("{\"ticker\":\"" + ticker + "\"," + ASSET_PREFIX + model + "}"))
            .andExpect(status().isCreated()));
  }

  private String backtestOf(String simulation, int pathIndex) throws Exception {
    String simulationId = JsonPath.read(simulation, "$.id");
    return bodyOf(
        mockMvc
            .perform(
                post(
                        "/api/v1/simulations/{id}/paths/{pathIndex}/backtests",
                        simulationId,
                        pathIndex)
                    .contentType(APPLICATION_JSON)
                    .content(STRATEGY))
            .andExpect(status().isOk()));
  }

  private static String bodyOf(ResultActions result) throws Exception {
    return result.andReturn().getResponse().getContentAsString();
  }

  private String simulateOk(String request) throws Exception {
    return bodyOf(simulate(request).andExpect(status().isOk()));
  }

  private static String replacing(String target, String replacement) {
    String request = BASE_REQUEST.replace(target, replacement);
    assertThat(request).as("request fixture must contain %s", target).isNotEqualTo(BASE_REQUEST);
    return request;
  }

  private static String withParameters(String parameters) {
    return replacing("\"parameters\":{}", "\"parameters\":" + parameters);
  }

  private int storedSimulations() throws Exception {
    String body = bodyOf(mockMvc.perform(get("/api/v1/simulations")).andExpect(status().isOk()));
    List<Object> simulations = JsonPath.read(body, "$");
    return simulations.size();
  }

  @Test
  void simulates_requested_scenarios() throws Exception {
    String body =
        bodyOf(
            simulate(BASE_REQUEST)
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
                .andExpect(jsonPath("$.scenarioCount").value(PATHS))
                .andExpect(jsonPath("$.scenarios.length()").value(PATHS))
                .andExpect(jsonPath("$.summary.totalReturnPercent.mean").isNumber())
                .andExpect(jsonPath("$.summary.winRatePercent").exists())
                .andExpect(jsonPath("$.summary.profitablePercent").isNumber())
                .andExpect(jsonPath("$.histogram").isArray()));

    for (int i = 0; i < PATHS; i++) {
      assertThat((Integer) JsonPath.read(body, "$.scenarios[%d].index".formatted(i))).isEqualTo(i);
      assertThat(((Number) JsonPath.read(body, "$.scenarios[%d].seed".formatted(i))).longValue())
          .isEqualTo(SEED + i);
    }
    List<Integer> counts = JsonPath.read(body, "$.histogram[*].count");
    assertThat(counts.stream().mapToInt(Integer::intValue).sum()).isEqualTo(PATHS);
  }

  @Test
  void exposes_contract_fields() throws Exception {
    String body = simulateOk(BASE_REQUEST);

    Map<String, Object> response = JsonPath.read(body, "$");
    assertThat(response).containsOnlyKeys("scenarioCount", "summary", "histogram", "scenarios");
    Map<String, Object> summary = JsonPath.read(body, "$.summary");
    assertThat(summary.keySet())
        .containsExactly(
            "totalReturnPercent",
            "maxDrawdownPercent",
            "tradeCount",
            "winRatePercent",
            "profitablePercent",
            "contributedCapital",
            "finalCapital",
            "profit",
            "dcaReturnPercent",
            "dcaDifference",
            "uninvestedCash",
            "beatDcaPercent",
            "dcaProfit",
            "dcaFinalCapital",
            "dcaMaxDrawdownPercent",
            "dcaTradeCount",
            "dcaWinRatePercent");
    Map<String, Object> distribution = JsonPath.read(body, "$.summary.totalReturnPercent");
    assertThat(distribution).containsOnlyKeys("mean", "median", "p5", "p95", "worst", "best");
    List<Map<String, Object>> bins = JsonPath.read(body, "$.histogram");
    assertThat(bins)
        .isNotEmpty()
        .allSatisfy(bin ->
            assertThat(bin)
                .containsOnlyKeys("lowerPercent", "upperPercent", "count", "profitableCount"));
    List<Map<String, Object>> scenarios = JsonPath.read(body, "$.scenarios");
    assertThat(scenarios)
        .allSatisfy(scenario ->
            assertThat(scenario).containsOnlyKeys("index", "seed", "finalPrice", "metrics"));
  }

  @Test
  void without_contribution_summary_contributes_only_the_initial_capital() throws Exception {
    String body = simulateOk(BASE_REQUEST);

    Map<String, Object> contributed = JsonPath.read(body, "$.summary.contributedCapital");
    assertThat(contributed.values()).hasSize(6).containsOnly(10000.0);
  }

  @Test
  void without_contribution_every_scenario_dca_makes_one_buy() throws Exception {
    String body = simulateOk(BASE_REQUEST);

    Map<String, Object> dcaTrades = JsonPath.read(body, "$.summary.dcaTradeCount");
    assertThat(dcaTrades.values()).hasSize(6).containsOnly(1.0);
    List<Integer> perScenario = JsonPath.read(body, "$.scenarios[*].metrics.dcaTradeCount");
    assertThat(perScenario).isNotEmpty().containsOnly(1);
  }

  @Test
  void same_request_gives_identical_dca_summary() throws Exception {
    Object first = JsonPath.read(simulateOk(BASE_REQUEST), "$.summary");
    Object second = JsonPath.read(simulateOk(BASE_REQUEST), "$.summary");

    assertThat(second).isEqualTo(first);
  }

  @Test
  void beat_dca_percent_is_a_percentage() throws Exception {
    String body = simulateOk(BASE_REQUEST);

    double beatDca = JsonPath.read(body, "$.summary.beatDcaPercent");
    assertThat(beatDca).isBetween(0.0, 100.0);
  }

  @Test
  void histogram_spans_worst_to_best_return() throws Exception {
    String body = simulateOk(BASE_REQUEST);

    List<Map<String, Object>> bins = JsonPath.read(body, "$.histogram");
    double worst = JsonPath.read(body, "$.summary.totalReturnPercent.worst");
    double best = JsonPath.read(body, "$.summary.totalReturnPercent.best");
    assertThat(((Number) bins.getFirst().get("lowerPercent")).doubleValue()).isEqualTo(worst);
    assertThat(((Number) bins.getLast().get("upperPercent")).doubleValue()).isEqualTo(best);
    assertThat(bins)
        .allSatisfy(bin ->
            assertThat((Integer) bin.get("profitableCount"))
                .isBetween(0, (Integer) bin.get("count")));
  }

  @Test
  void same_request_returns_identical_body() throws Exception {
    String first = simulateOk(BASE_REQUEST);
    String second = simulateOk(BASE_REQUEST);

    assertThat(second).isEqualTo(first);
  }

  @Test
  void scenarios_match_backtests_of_a_stored_simulation() throws Exception {
    String simulation =
        bodyOf(
            mockMvc
                .perform(
                    post("/api/v1/simulations")
                        .contentType(APPLICATION_JSON)
                        .content("{\"ticker\":\"CAFIVE\"," + ASSET + "}"))
                .andExpect(status().isCreated()));
    String simulationId = JsonPath.read(simulation, "$.id");
    String summary = simulateOk(BASE_REQUEST);

    for (int i = 0; i < PATHS; i++) {
      String backtest =
          bodyOf(
              mockMvc
                  .perform(
                      post("/api/v1/simulations/{id}/paths/{pathIndex}/backtests", simulationId, i)
                          .contentType(APPLICATION_JSON)
                          .content(STRATEGY))
                  .andExpect(status().isOk()));
      Map<String, Object> expected = JsonPath.read(backtest, "$.metrics");
      Map<String, Object> actual = JsonPath.read(summary, "$.scenarios[%d].metrics".formatted(i));
      assertThat(actual).as("metrics of scenario %d", i).isEqualTo(expected);
      List<Object> closes = JsonPath.read(simulation, "$.paths[%d].candles[*].close".formatted(i));
      Object finalPrice = JsonPath.read(summary, "$.scenarios[%d].finalPrice".formatted(i));
      assertThat(finalPrice).as("final price of scenario %d", i).isEqualTo(closes.getLast());
    }
  }

  @Test
  void omitted_model_parameters_use_the_model_defaults() throws Exception {
    String defaults =
        simulateOk(replacing("\"parameters\":{" + MODEL_PARAMETERS + "}", "\"parameters\":{}"));

    assertThat(defaults).isEqualTo(simulateOk(BASE_REQUEST));
  }

  @ParameterizedTest(name = "scenario {0}")
  @ValueSource(ints = {0, 1, 2})
  void scenario_close_equals_the_final_price_of_the_batch(int index) throws Exception {
    String detail = scenarioOk(index);
    String summary = simulateOk(BASE_REQUEST);

    Object lastClose = JsonPath.read(detail, "$.candles[-1].close");
    Object finalPrice = JsonPath.read(summary, "$.scenarios[%d].finalPrice".formatted(index));
    assertThat(lastClose).isEqualTo(finalPrice);
  }

  @Test
  void does_not_store_assets() throws Exception {
    int before = storedSimulations();

    simulateOk(BASE_REQUEST);

    assertThat(storedSimulations()).isEqualTo(before);
  }

  @Test
  void single_scenario_statistics_equal_its_metrics() throws Exception {
    String body = simulateOk(replacing("\"paths\":5", "\"paths\":1"));

    double totalReturn = JsonPath.read(body, "$.scenarios[0].metrics.totalReturnPercent");
    Map<String, Object> distribution = JsonPath.read(body, "$.summary.totalReturnPercent");
    assertThat(distribution.values())
        .allSatisfy(value -> assertThat(((Number) value).doubleValue()).isEqualTo(totalReturn));
    List<Integer> counts = JsonPath.read(body, "$.histogram[*].count");
    assertThat(counts).containsExactly(1);
  }

  @Test
  void win_rate_is_null_when_no_scenario_trades() throws Exception {
    // Precio plano: las dos medias coinciden en cada sesión, no hay cruces ni operaciones.
    String flat =
        replacing(
            "\"annualDrift\":\"0.08\",\"annualVolatility\":\"0.25\"",
            "\"annualDrift\":\"0\",\"annualVolatility\":\"0\"");

    simulate(flat)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.summary.winRatePercent").value(nullValue()))
        .andExpect(jsonPath("$.summary.tradeCount.best").value(0.0))
        .andExpect(jsonPath("$.summary.profitablePercent").value(0.0))
        .andExpect(jsonPath("$.scenarios[*].metrics.winRatePercent").value(everyItem(nullValue())));
  }

  static Stream<Arguments> invalidRequests() {
    return Stream.of(
        invalid(
            "paths 0",
            "\"paths\":5",
            "\"paths\":0",
            VALIDATION_FAILED,
            "$.errors",
            startsWith("paths ")),
        invalid(
            "days 0",
            "\"days\":60",
            "\"days\":0",
            VALIDATION_FAILED,
            "$.errors",
            startsWith("days ")),
        invalid(
            "initialPrice 0",
            "\"initialPrice\":100.0",
            "\"initialPrice\":0",
            VALIDATION_FAILED,
            "$.errors",
            startsWith("initialPrice ")),
        Arguments.of(
            "negative volatility",
            replacing("\"annualVolatility\":\"0.25\"", "\"annualVolatility\":\"-0.1\""),
            INVALID_PARAMETERS,
            "$.parameter",
            equalTo("annualVolatility")),
        Arguments.of(
            "volatility above 200 %",
            replacing("\"annualVolatility\":\"0.25\"", "\"annualVolatility\":\"2.5\""),
            INVALID_PARAMETERS,
            "$.parameter",
            equalTo("annualVolatility")),
        Arguments.of(
            "non numeric drift",
            replacing("\"annualDrift\":\"0.08\"", "\"annualDrift\":\"alto\""),
            INVALID_PARAMETERS,
            "$.parameter",
            equalTo("annualDrift")),
        Arguments.of(
            "unknown model parameter",
            replacing("\"annualDrift\":\"0.08\"", "\"beta\":\"1\""),
            INVALID_PARAMETERS,
            "$.parameter",
            equalTo("beta")),
        Arguments.of(
            "unknown model",
            replacing("\"modelId\":\"gbm\"", "\"modelId\":\"foo\""),
            "Modelo desconocido",
            "$.status",
            equalTo(400)),
        invalid(
            "blank model id",
            "\"modelId\":\"gbm\"",
            "\"modelId\":\"\"",
            VALIDATION_FAILED,
            "$.errors",
            startsWith("model.modelId ")),
        invalid(
            "missing model",
            "\"initialPrice\":100.0,\"model\":" + MODEL,
            "\"initialPrice\":100.0",
            VALIDATION_FAILED,
            "$.errors",
            startsWith("model ")),
        invalid(
            "missing strategy",
            ",\"strategy\":" + STRATEGY,
            "",
            VALIDATION_FAILED,
            "$.errors",
            startsWith("strategy ")),
        invalid(
            "missing seed", "\"seed\":42,", "", VALIDATION_FAILED, "$.errors", startsWith("seed ")),
        invalid(
            "capital 0",
            "\"initialCapital\":10000",
            "\"initialCapital\":0",
            VALIDATION_FAILED,
            "$.errors",
            equalTo(
                "strategy.capitalOrContribution El capital inicial y la aportación mensual no"
                    + " pueden ser ambos 0")),
        invalid(
            "commission 5.1",
            "\"commissionPercent\":0",
            "\"commissionPercent\":5.1",
            VALIDATION_FAILED,
            "$.errors",
            equalTo("strategy.commissionPercent La comisión debe estar entre 0 y 5 %")),
        Arguments.of(
            "paths 101",
            replacing("\"paths\":5", "\"paths\":101"),
            LIMIT_EXCEEDED,
            "$.detail",
            equalTo("paths must be <= 100")),
        Arguments.of(
            "days 5041",
            replacing("\"days\":60", "\"days\":5041"),
            LIMIT_EXCEEDED,
            "$.detail",
            equalTo("days must be <= 5040")));
  }

  private static Arguments invalid(
      String name,
      String target,
      String replacement,
      String title,
      String path,
      Matcher<String> error) {
    return Arguments.of(name, replacing(target, replacement), title, path, hasItem(error));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidRequests")
  void rejects_invalid_request(
      String name, String request, String title, String path, Matcher<?> expected)
      throws Exception {
    simulate(request)
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(title))
        .andExpect(jsonPath(path).value(expected));
  }

  @Test
  void rejects_short_window_not_lower_than_long() throws Exception {
    simulate(withParameters("{\"shortWindow\":\"21\",\"longWindow\":\"21\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(INVALID_PARAMETERS))
        .andExpect(jsonPath("$.parameter").value("shortWindow"));
  }

  @Test
  void rejects_long_window_without_enough_sessions() throws Exception {
    simulate(withParameters("{\"longWindow\":\"60\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(INVALID_PARAMETERS))
        .andExpect(jsonPath("$.parameter").value("longWindow"))
        .andExpect(jsonPath("$.detail").value("No hay suficientes sesiones para esta ventana"));
  }

  @Test
  void unknown_strategy_is_400() throws Exception {
    simulate(replacing("\"ma-crossover\"", "\"foo\""))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Estrategia desconocida"));
  }

  @Test
  void omitted_parameters_use_strategy_defaults() throws Exception {
    simulate(replacing("\"parameters\":{},", ""))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.scenarioCount").value(PATHS));
  }

  @Test
  void scenario_detail_matches_its_summary_row() throws Exception {
    String detail =
        bodyOf(
            scenario(SCENARIO, BASE_REQUEST)
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
                .andExpect(jsonPath("$.index").value(SCENARIO))
                .andExpect(jsonPath("$.seed").value(SEED + SCENARIO))
                .andExpect(jsonPath("$.candles.length()").value(DAYS))
                .andExpect(jsonPath("$.indicators.length()").value(2))
                .andExpect(jsonPath("$.indicators[0].values.length()").value(DAYS))
                .andExpect(jsonPath("$.indicators[1].values.length()").value(DAYS)));
    String summary = simulateOk(BASE_REQUEST);

    Map<String, Object> response = JsonPath.read(detail, "$");
    assertThat(response)
        .containsOnlyKeys("index", "seed", "candles", "metrics", "trades", "indicators", "model");
    Map<String, Object> metrics = JsonPath.read(detail, "$.metrics");
    Map<String, Object> row = JsonPath.read(summary, "$.scenarios[%d].metrics".formatted(SCENARIO));
    assertThat(metrics).isEqualTo(row);
    Object lastClose = JsonPath.read(detail, "$.candles[-1].close");
    Object finalPrice = JsonPath.read(summary, "$.scenarios[%d].finalPrice".formatted(SCENARIO));
    assertThat(lastClose).isEqualTo(finalPrice);
    List<Object> trades = JsonPath.read(detail, "$.trades");
    assertThat(trades).hasSize((Integer) JsonPath.read(detail, "$.metrics.tradeCount"));
  }

  @Test
  void scenario_detail_reports_the_model_of_the_request() throws Exception {
    scenario(SCENARIO, BASE_REQUEST)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.model.id").value("gbm"))
        .andExpect(jsonPath("$.model.name").value("Browniano geométrico"))
        .andExpect(jsonPath("$.model.referenceVolatility").value(0.25))
        .andExpect(jsonPath("$.model.parameters[0].name").value("annualDrift"))
        .andExpect(jsonPath("$.model.parameters[0].value").value("0.08"))
        .andExpect(jsonPath("$.model.parameters[1].name").value("annualVolatility"))
        .andExpect(jsonPath("$.model.parameters[1].value").value("0.25"));
  }

  @Test
  void scenario_detail_reports_the_gjr_garch_model_of_the_request() throws Exception {
    scenario(SCENARIO, strategyRequest(GJR_MODEL))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.model.id").value("gjr-garch-t"))
        .andExpect(jsonPath("$.model.referenceVolatility").value(0.25))
        .andExpect(jsonPath("$.model.parameters.length()").value(6));
  }

  static Stream<Arguments> invalidGjrRequests() {
    return SimulationControllerTest.invalidGjrParameters()
        .flatMap(arguments -> {
          Object[] values = arguments.get();
          String model = "{\"modelId\":\"gjr-garch-t\",\"parameters\":" + values[0] + "}";
          return Stream.of("", "/scenarios/0")
              .map(endpoint -> Arguments.of(endpoint, model, values[1], values[2]));
        });
  }

  @ParameterizedTest(name = "{0} {2}")
  @MethodSource("invalidGjrRequests")
  void rejects_invalid_gjr_garch_parameters_with_the_offending_field(
      String endpoint, String model, String field, String message) throws Exception {
    mockMvc
        .perform(
            post(STRATEGY_SIMULATIONS + endpoint)
                .contentType(APPLICATION_JSON)
                .content(strategyRequest(model)))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(INVALID_PARAMETERS))
        .andExpect(jsonPath("$.parameter").value(field))
        .andExpect(jsonPath("$.detail").value(message));
  }

  @Test
  void scenario_detail_model_follows_the_requested_volatility() throws Exception {
    String request =
        BASE_REQUEST.replace("\"annualVolatility\":\"0.25\"", "\"annualVolatility\":\"0.4\"");

    scenario(SCENARIO, request)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.model.referenceVolatility").value(0.4))
        .andExpect(jsonPath("$.model.parameters[1].value").value("0.4"));
  }

  static Stream<Arguments> modelsWithTheirTicker() {
    return Stream.of(
        Arguments.of("gbm", "CAFIVE", MODEL), Arguments.of("gjr", "GJRFIVE", GJR_MODEL));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("modelsWithTheirTicker")
  void scenario_candles_match_a_stored_simulation(String name, String ticker, String model)
      throws Exception {
    String simulation = storeSimulation(ticker, model);
    String backtest = backtestOf(simulation, SCENARIO);
    String request = strategyRequest(model);
    String detail = scenarioOk(SCENARIO, request);
    String summary = simulateOk(request);
    Object lastClose = JsonPath.read(detail, "$.candles[-1].close");
    Object finalPrice = JsonPath.read(summary, "$.scenarios[%d].finalPrice".formatted(SCENARIO));
    assertThat(lastClose).as("final price of the batch").isEqualTo(finalPrice);
    Object batchMetrics = JsonPath.read(summary, "$.scenarios[%d].metrics".formatted(SCENARIO));
    assertThat((Object) JsonPath.read(detail, "$.metrics")).isEqualTo(batchMetrics);

    List<Object> expectedCandles =
        JsonPath.read(simulation, "$.paths[%d].candles".formatted(SCENARIO));
    List<Object> candles = JsonPath.read(detail, "$.candles");
    assertThat(candles).isEqualTo(expectedCandles);
    for (String field : List.of("metrics", "trades", "indicators")) {
      Object expected = JsonPath.read(backtest, "$." + field);
      Object actual = JsonPath.read(detail, "$." + field);
      assertThat(actual).as(field).isEqualTo(expected);
    }
  }

  private static String withContribution(String initialCapital, String monthlyContribution) {
    return replacing(
        "\"initialCapital\":10000,\"commissionPercent\":0",
        "\"initialCapital\":"
            + initialCapital
            + ",\"commissionPercent\":0,\"monthlyContribution\":"
            + monthlyContribution);
  }

  @Test
  void scenario_with_zero_capital_and_contribution_reports_contributed_capital() throws Exception {
    String detail = scenarioOk(0, withContribution("0", "500"));

    List<String> dates = JsonPath.read(detail, "$.candles[*].date");
    long months =
        dates.stream().map(date -> date.substring(0, "yyyy-MM".length())).distinct().count();
    double contributed = JsonPath.read(detail, "$.metrics.contributedCapital");
    assertThat(months).isGreaterThan(1);
    assertThat(contributed).isEqualTo(500.0 * months);
  }

  @Test
  void same_request_with_contribution_returns_the_same_body() throws Exception {
    String request = withContribution("10000", "500");

    String first = simulateOk(request);
    String second = simulateOk(request);

    assertThat(second).isEqualTo(first);
  }

  @Test
  void rejects_negative_contribution_in_the_strategy_block() throws Exception {
    simulate(withContribution("10000", "-1"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.title").value(VALIDATION_FAILED))
        .andExpect(
            jsonPath("$.errors")
                .value(
                    hasItem(
                        "strategy.monthlyContribution La aportación mensual debe ser 0 o mayor")));
  }

  @Test
  void same_scenario_request_returns_identical_body() throws Exception {
    String first = scenarioOk(SCENARIO);
    String second = scenarioOk(SCENARIO);

    assertThat(second).isEqualTo(first);
  }

  @ParameterizedTest(name = "index {0}")
  @ValueSource(ints = {PATHS, -1})
  void unknown_scenario_is_404(int index) throws Exception {
    scenario(index, BASE_REQUEST)
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Escenario no encontrado"));
  }

  static Stream<Arguments> invalidScenarioRequests() {
    return Stream.concat(
        invalidRequests(),
        Stream.of(
            Arguments.of(
                "short window not lower than long",
                withParameters("{\"shortWindow\":\"21\",\"longWindow\":\"21\"}"),
                INVALID_PARAMETERS,
                "$.parameter",
                equalTo("shortWindow")),
            Arguments.of(
                "long window without enough sessions",
                withParameters("{\"longWindow\":\"60\"}"),
                INVALID_PARAMETERS,
                "$.parameter",
                equalTo("longWindow")),
            Arguments.of(
                "unknown strategy",
                replacing("\"ma-crossover\"", "\"foo\""),
                "Estrategia desconocida",
                "$.status",
                equalTo(400))));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidScenarioRequests")
  void scenario_rejects_invalid_request(
      String name, String request, String title, String path, Matcher<?> expected)
      throws Exception {
    scenario(0, request)
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(title))
        .andExpect(jsonPath(path).value(expected));
  }

  @Test
  void scenario_does_not_store_assets() throws Exception {
    int before = storedSimulations();

    scenarioOk(SCENARIO);

    assertThat(storedSimulations()).isEqualTo(before);
  }

  private static String donchian(String parameters) {
    return replacing("\"ma-crossover\"", "\"donchian-breakout\"")
        .replace("\"parameters\":{}", "\"parameters\":" + parameters);
  }

  @Test
  void simulates_donchian_breakout_scenarios() throws Exception {
    simulate(donchian("{}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.scenarioCount").value(PATHS))
        .andExpect(jsonPath("$.scenarios.length()").value(PATHS));
  }

  @Test
  void donchian_scenario_detail_has_channel_lines() throws Exception {
    scenario(SCENARIO, donchian("{}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.indicators.length()").value(2))
        .andExpect(jsonPath("$.indicators[0].label").value("Máximo 20"))
        .andExpect(jsonPath("$.indicators[1].label").value("Mínimo 10"))
        .andExpect(jsonPath("$.indicators[0].values.length()").value(DAYS))
        .andExpect(jsonPath("$.indicators[1].values.length()").value(DAYS));
  }

  @ParameterizedTest(name = "{0}")
  @ValueSource(strings = {"", "/scenarios/0"})
  void rejects_donchian_window_without_enough_sessions(String endpoint) throws Exception {
    mockMvc
        .perform(
            post(STRATEGY_SIMULATIONS + endpoint)
                .contentType(APPLICATION_JSON)
                .content(donchian("{\"entryWindow\":\"60\"}")))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(INVALID_PARAMETERS))
        .andExpect(jsonPath("$.parameter").value("entryWindow"))
        .andExpect(jsonPath("$.detail").value("No hay suficientes sesiones para esta ventana"));
  }

  private static String buyTheDip(String parameters) {
    return replacing("\"ma-crossover\"", "\"buy-the-dip\"")
        .replace("\"parameters\":{}", "\"parameters\":" + parameters);
  }

  @Test
  void simulates_buy_the_dip_with_monthly_contributions() throws Exception {
    String request =
        buyTheDip("{}")
            .replace(
                "\"initialCapital\":10000,\"commissionPercent\":0",
                "\"initialCapital\":1000,\"commissionPercent\":0,\"monthlyContribution\":100");

    String body = simulateOk(request);

    assertThat((Object) JsonPath.read(body, "$.scenarioCount")).isEqualTo(PATHS);
    Map<String, Object> summary = JsonPath.read(body, "$.summary");
    assertThat(summary)
        .containsKeys(
            "totalReturnPercent", "dcaReturnPercent",
            "profit", "dcaProfit",
            "finalCapital", "dcaFinalCapital",
            "maxDrawdownPercent", "dcaMaxDrawdownPercent",
            "tradeCount", "dcaTradeCount",
            "winRatePercent", "dcaWinRatePercent");
  }

  @Test
  void buy_the_dip_scenario_detail_has_the_peak_line() throws Exception {
    scenario(SCENARIO, buyTheDip("{}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.indicators.length()").value(1))
        .andExpect(jsonPath("$.indicators[0].label").value("Máximo 252"))
        .andExpect(jsonPath("$.indicators[0].values.length()").value(DAYS));
  }

  @Test
  void rejects_buy_the_dip_window_out_of_range() throws Exception {
    simulate(buyTheDip("{\"peakWindow\":\"1261\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(INVALID_PARAMETERS))
        .andExpect(jsonPath("$.parameter").value("peakWindow"));
  }

  private static String weekday(String parameters) {
    return replacing("\"ma-crossover\"", "\"weekday\"")
        .replace("\"parameters\":{}", "\"parameters\":" + parameters);
  }

  @Test
  void simulates_weekday_scenarios() throws Exception {
    String body = simulateOk(weekday("{}"));

    assertThat((Integer) JsonPath.read(body, "$.scenarioCount")).isEqualTo(PATHS);
    List<Integer> tradeCounts = JsonPath.read(body, "$.scenarios[*].metrics.tradeCount");
    assertThat(tradeCounts).hasSize(PATHS).containsOnly(12);
  }

  @Test
  void weekday_scenario_detail_trades_at_the_close() throws Exception {
    String detail = scenarioOk(SCENARIO, weekday("{}"));

    List<Map<String, Object>> candles = JsonPath.read(detail, "$.candles");
    Map<Object, Object> closes =
        candles.stream().collect(Collectors.toMap(c -> c.get("date"), c -> c.get("close")));
    List<Map<String, Object>> trades = JsonPath.read(detail, "$.trades");
    assertThat(trades)
        .hasSize(12)
        .allSatisfy(trade -> {
          assertThat(trade.get("entryPrice")).isEqualTo(closes.get(trade.get("entryDate")));
          assertThat(trade.get("exitPrice")).isEqualTo(closes.get(trade.get("exitDate")));
        });
  }

  @ParameterizedTest(name = "{0}")
  @ValueSource(strings = {"", "/scenarios/0"})
  void rejects_weekday_with_the_same_day(String endpoint) throws Exception {
    mockMvc
        .perform(
            post(STRATEGY_SIMULATIONS + endpoint)
                .contentType(APPLICATION_JSON)
                .content(weekday("{\"sellDay\":\"Lunes\"}")))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(INVALID_PARAMETERS))
        .andExpect(jsonPath("$.parameter").value("sellDay"));
  }
}
