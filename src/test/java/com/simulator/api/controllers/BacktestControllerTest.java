package com.simulator.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class BacktestControllerTest {

  private static final int DAYS = 60;

  private static final String SIMULATION_REQUEST =
      """
      {
        "ticker": "BTST",
        "startDate": "2026-01-02",
        "days": 60,
        "paths": 2,
        "seed": 42,
        "initialPrice": 100.0,
        "model": {
          "modelId": "gbm",
          "parameters": {"annualDrift": "0.08", "annualVolatility": "0.25"}
        }
      }
      """;

  private static final String BASE_REQUEST =
      """
      {"strategyId":"ma-crossover","parameters":{},"initialCapital":10000,"commissionPercent":0}
      """;

  private static final String BACKTESTS = "/api/v1/simulations/{id}/paths/{pathIndex}/backtests";
  private static final String INVALID_PARAMETERS = "Parámetros de estrategia no válidos";
  private static final String CAPITAL_ERROR =
      "initialCapital El capital inicial debe ser 0 o mayor";
  private static final String BOTH_ZERO_ERROR =
      "capitalOrContribution El capital inicial y la aportación mensual no pueden ser ambos 0";
  private static final String CONTRIBUTION_ERROR =
      "monthlyContribution La aportación mensual debe ser 0 o mayor";
  private static final String COMMISSION_ERROR =
      "commissionPercent La comisión debe estar entre 0 y 5 %";

  @Autowired private MockMvc mockMvc;

  private String simulation;
  private String simulationId;

  @BeforeEach
  void createSimulation() throws Exception {
    simulation =
        mockMvc
            .perform(
                post("/api/v1/simulations")
                    .contentType(APPLICATION_JSON)
                    .content(SIMULATION_REQUEST))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    simulationId = JsonPath.read(simulation, "$.id");
  }

  private ResultActions backtest(Object pathIndex, String request) throws Exception {
    return mockMvc.perform(
        post(BACKTESTS, simulationId, pathIndex).contentType(APPLICATION_JSON).content(request));
  }

  private ResultActions backtest(String request) throws Exception {
    return backtest(0, request);
  }

  private static String withParameters(String parameters) {
    return BASE_REQUEST.replace("\"parameters\":{}", "\"parameters\":" + parameters);
  }

  private static String withMoney(String initialCapital, String commissionPercent) {
    return BASE_REQUEST
        .replace("\"initialCapital\":10000", "\"initialCapital\":" + initialCapital)
        .replace("\"commissionPercent\":0", "\"commissionPercent\":" + commissionPercent);
  }

  private String bodyOf(ResultActions result) throws Exception {
    return result.andReturn().getResponse().getContentAsString();
  }

  @Test
  void runs_backtest_with_defaults() throws Exception {
    backtest(BASE_REQUEST)
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
        .andExpect(jsonPath("$.simulationId").value(simulationId))
        .andExpect(jsonPath("$.strategyId").value("ma-crossover"))
        .andExpect(jsonPath("$.pathIndex").value(0))
        .andExpect(jsonPath("$.metrics.initialCapital").value(10000.0))
        .andExpect(jsonPath("$.indicators.length()").value(2))
        .andExpect(jsonPath("$.indicators[0].label").value("SMA 7"))
        .andExpect(jsonPath("$.indicators[1].label").value("SMA 21"))
        .andExpect(jsonPath("$.indicators[0].values.length()").value(DAYS))
        .andExpect(jsonPath("$.indicators[1].values.length()").value(DAYS))
        .andExpect(jsonPath("$.indicators[0].values[5]").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.indicators[0].values[6]").isNumber())
        .andExpect(jsonPath("$.indicators[1].values[19]").value(Matchers.nullValue()))
        .andExpect(jsonPath("$.indicators[1].values[20]").isNumber());
  }

  @Test
  void trade_count_matches_listed_trades() throws Exception {
    String body = bodyOf(backtest(BASE_REQUEST).andExpect(status().isOk()));

    int tradeCount = JsonPath.read(body, "$.metrics.tradeCount");
    List<Object> trades = JsonPath.read(body, "$.trades");
    assertThat(trades).hasSize(tradeCount);
  }

  @Test
  void runs_backtest_on_another_scenario() throws Exception {
    backtest(1, BASE_REQUEST)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.pathIndex").value(1));
  }

  @Test
  void omitted_parameters_use_strategy_defaults() throws Exception {
    String request =
        """
        {"strategyId":"ma-crossover","initialCapital":10000,"commissionPercent":0}
        """;

    backtest(request)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.indicators[0].label").value("SMA 7"))
        .andExpect(jsonPath("$.indicators[1].label").value("SMA 21"));
  }

  @Test
  void applies_given_parameters() throws Exception {
    backtest(withParameters("{\"maType\":\"EMA\",\"shortWindow\":\"5\",\"longWindow\":\"10\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.indicators[0].label").value("EMA 5"))
        .andExpect(jsonPath("$.indicators[1].label").value("EMA 10"));
  }

  @Test
  void exposes_every_metric() throws Exception {
    String body = bodyOf(backtest(BASE_REQUEST).andExpect(status().isOk()));

    Map<String, Object> metrics = JsonPath.read(body, "$.metrics");
    assertThat(List.copyOf(metrics.keySet()))
        .containsExactly(
            "initialCapital",
            "finalCapital",
            "totalReturnPercent",
            "tradeCount",
            "winningTrades",
            "winRatePercent",
            "maxDrawdownPercent",
            "contributedCapital",
            "profit",
            "uninvestedCash",
            "dcaFinalCapital",
            "dcaReturnPercent",
            "dcaDifference",
            "dcaMaxDrawdownPercent",
            "dcaTradeCount",
            "dcaWinningTrades",
            "dcaWinRatePercent");
  }

  @Test
  void without_contribution_dca_makes_one_buy() throws Exception {
    String body = bodyOf(backtest(BASE_REQUEST).andExpect(status().isOk()));

    int winning = JsonPath.read(body, "$.metrics.dcaWinningTrades");
    assertThat(JsonPath.<Integer>read(body, "$.metrics.dcaTradeCount")).isEqualTo(1);
    assertThat(winning).isIn(0, 1);
    assertThat(JsonPath.<Double>read(body, "$.metrics.dcaWinRatePercent"))
        .isEqualTo(winning * 100.0);
    assertThat(JsonPath.<Double>read(body, "$.metrics.dcaMaxDrawdownPercent"))
        .isGreaterThanOrEqualTo(0.0)
        .isLessThan(100.0);
  }

  @Test
  void dca_trade_count_matches_the_contributions() throws Exception {
    String body = bodyOf(backtest(withContribution("10000", "500")).andExpect(status().isOk()));

    List<Object> contributions = JsonPath.read(body, "$.contributions");
    assertThat(JsonPath.<Integer>read(body, "$.metrics.dcaTradeCount"))
        .isEqualTo(contributions.size());
  }

  private static String withContribution(String initialCapital, String monthlyContribution) {
    return withMoney(initialCapital, "0")
        .replace(
            "\"commissionPercent\":0",
            "\"commissionPercent\":0,\"monthlyContribution\":" + monthlyContribution);
  }

  @Test
  void accepts_zero_capital_with_a_monthly_contribution() throws Exception {
    String body = bodyOf(backtest(withContribution("0", "500")).andExpect(status().isOk()));

    double contributed = JsonPath.read(body, "$.metrics.contributedCapital");
    double totalReturn = JsonPath.read(body, "$.metrics.totalReturnPercent");
    assertThat(contributed).isPositive().isEqualTo(Math.rint(contributed / 500) * 500);
    assertThat(totalReturn).isFinite();
  }

  @Test
  void rejects_zero_capital_with_an_explicit_zero_contribution() throws Exception {
    backtest(withContribution("0", "0"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.title").value("Validation failed"))
        .andExpect(jsonPath("$.errors").value(Matchers.hasItem(BOTH_ZERO_ERROR)));
  }

  @Test
  void rejects_negative_contribution() throws Exception {
    backtest(withContribution("10000", "-1"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Validation failed"))
        .andExpect(jsonPath("$.errors").value(Matchers.hasItem(CONTRIBUTION_ERROR)));
  }

  @Test
  void a_missing_contribution_behaves_as_zero() throws Exception {
    String missing = bodyOf(backtest(BASE_REQUEST).andExpect(status().isOk()));
    String explicitZero =
        bodyOf(backtest(withContribution("10000", "0")).andExpect(status().isOk()));

    assertThat(explicitZero).isEqualTo(missing);
  }

  @Test
  void without_contribution_the_dca_invests_only_the_initial_capital() throws Exception {
    String body = bodyOf(backtest(BASE_REQUEST).andExpect(status().isOk()));

    double initialCapital = JsonPath.read(body, "$.metrics.initialCapital");
    double contributed = JsonPath.read(body, "$.metrics.contributedCapital");
    assertThat(contributed).isEqualTo(initialCapital);
  }

  @Test
  void exposes_every_trade_field() throws Exception {
    // Ventanas cortas sobre 60 sesiones para forzar al menos un cruce y, por tanto, una operación.
    String body =
        bodyOf(
            backtest(withParameters("{\"shortWindow\":\"2\",\"longWindow\":\"3\"}"))
                .andExpect(status().isOk()));

    List<Map<String, Object>> trades = JsonPath.read(body, "$.trades");
    assertThat(trades).isNotEmpty();
    assertThat(trades)
        .allSatisfy(trade ->
            assertThat(trade)
                .containsOnlyKeys(
                    "entryDate",
                    "entryPrice",
                    "exitDate",
                    "exitPrice",
                    "shares",
                    "entryCapital",
                    "exitCapital",
                    "profit",
                    "returnPercent",
                    "closedAtEnd"));
    assertThat((String) trades.getFirst().get("entryDate")).matches("\\d{4}-\\d{2}-\\d{2}");
    assertThat(trades)
        .allSatisfy(trade ->
            assertThat(number(trade, "profit"))
                .isCloseTo(
                    number(trade, "exitCapital") - number(trade, "entryCapital"), within(0.011)));
  }

  private static double number(Map<String, Object> map, String key) {
    return ((Number) map.get(key)).doubleValue();
  }

  @Test
  void lists_each_contribution_with_its_date() throws Exception {
    // startDate es viernes: el motor genera la primera vela el lunes 2026-01-05 y la aportación
    // inicial cae en esa vela.
    String body = bodyOf(backtest(withContribution("10000", "500")).andExpect(status().isOk()));

    List<Map<String, Object>> contributions = JsonPath.read(body, "$.contributions");
    assertThat(contributions)
        .containsExactly(
            Map.of("date", "2026-01-05", "amount", 10_500.0),
            Map.of("date", "2026-02-02", "amount", 500.0),
            Map.of("date", "2026-03-02", "amount", 500.0));
    double total = contributions.stream().mapToDouble(c -> number(c, "amount")).sum();
    assertThat(total).isEqualTo(JsonPath.<Double>read(body, "$.metrics.contributedCapital"));
  }

  @Test
  void without_monthly_contribution_lists_only_the_initial_capital() throws Exception {
    // La primera vela es el lunes 2026-01-05, el siguiente día hábil a startDate (viernes).
    backtest(BASE_REQUEST)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.contributions.length()").value(1))
        .andExpect(jsonPath("$.contributions[0].date").value("2026-01-05"))
        .andExpect(jsonPath("$.contributions[0].amount").value(10000.0));
  }

  @Test
  void equity_has_one_point_per_session() throws Exception {
    backtest(BASE_REQUEST)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.equity.strategy.length()").value(DAYS))
        .andExpect(jsonPath("$.equity.dca.length()").value(DAYS))
        .andExpect(jsonPath("$.equity.contributed.length()").value(DAYS));
  }

  @ParameterizedTest
  @ValueSource(strings = {"10000|0", "10000|500", "0|500"})
  void last_equity_points_match_the_metrics(String money) throws Exception {
    String[] parts = money.split("\\|");
    String body = bodyOf(backtest(withContribution(parts[0], parts[1])).andExpect(status().isOk()));

    assertThat(JsonPath.<Double>read(body, "$.equity.strategy[59]"))
        .isEqualTo(JsonPath.<Double>read(body, "$.metrics.finalCapital"));
    assertThat(JsonPath.<Double>read(body, "$.equity.dca[59]"))
        .isEqualTo(JsonPath.<Double>read(body, "$.metrics.dcaFinalCapital"));
    assertThat(JsonPath.<Double>read(body, "$.equity.contributed[59]"))
        .isEqualTo(JsonPath.<Double>read(body, "$.metrics.contributedCapital"));
  }

  @Test
  void without_contributions_the_contributed_series_is_flat() throws Exception {
    String body = bodyOf(backtest(BASE_REQUEST).andExpect(status().isOk()));

    List<Double> contributed = JsonPath.read(body, "$.equity.contributed");
    assertThat(contributed).hasSize(DAYS).containsOnly(10_000.0);
  }

  @Test
  void same_request_returns_identical_body() throws Exception {
    String first = bodyOf(backtest(BASE_REQUEST).andExpect(status().isOk()));
    String second = bodyOf(backtest(BASE_REQUEST).andExpect(status().isOk()));

    assertThat(second).isEqualTo(first);
  }

  @Test
  void rejects_short_window_not_lower_than_long() throws Exception {
    backtest(withParameters("{\"shortWindow\":\"21\",\"longWindow\":\"21\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(INVALID_PARAMETERS))
        .andExpect(jsonPath("$.parameter").value("shortWindow"))
        .andExpect(jsonPath("$.detail").value("La ventana corta debe ser menor que la larga"));
  }

  @Test
  void rejects_long_window_without_enough_sessions() throws Exception {
    backtest(withParameters("{\"longWindow\":\"60\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(INVALID_PARAMETERS))
        .andExpect(jsonPath("$.parameter").value("longWindow"))
        .andExpect(jsonPath("$.detail").value("No hay suficientes sesiones para esta ventana"));
  }

  @Test
  void rejects_non_integer_parameter() throws Exception {
    backtest(withParameters("{\"shortWindow\":\"abc\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.title").value(INVALID_PARAMETERS))
        .andExpect(jsonPath("$.parameter").value("shortWindow"));
  }

  @Test
  void rejects_unknown_parameter() throws Exception {
    backtest(withParameters("{\"foo\":\"1\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.title").value(INVALID_PARAMETERS))
        .andExpect(jsonPath("$.parameter").value("foo"))
        .andExpect(jsonPath("$.detail").value("Parámetro desconocido"));
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "0     | 0    | " + BOTH_ZERO_ERROR,
        "-5    | 0    | " + CAPITAL_ERROR,
        "10000 | -0.1 | " + COMMISSION_ERROR,
        "10000 | 5.1  | " + COMMISSION_ERROR
      })
  void rejects_invalid_capital_or_commission(
      String initialCapital, String commissionPercent, String expectedError) throws Exception {
    backtest(withMoney(initialCapital, commissionPercent))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Validation failed"))
        .andExpect(jsonPath("$.errors").value(Matchers.hasItem(expectedError)));
  }

  @Test
  void accepts_maximum_commission() throws Exception {
    backtest(withMoney("10000", "5")).andExpect(status().isOk());
  }

  @ParameterizedTest
  @ValueSource(strings = {"initialCapital", "commissionPercent", "strategyId"})
  void rejects_missing_required_field(String field) throws Exception {
    String request = BASE_REQUEST.replaceAll(",?\"" + field + "\":[^,}]+", "").replace("{,", "{");

    backtest(request)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.title").value("Validation failed"))
        .andExpect(jsonPath("$.errors").value(Matchers.hasItem(Matchers.startsWith(field + " "))));
  }

  @Test
  void unknown_strategy_is_400() throws Exception {
    backtest(BASE_REQUEST.replace("\"ma-crossover\"", "\"foo\""))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Estrategia desconocida"))
        .andExpect(jsonPath("$.detail").value("No existe la estrategia «foo»"));
  }

  @Test
  void unknown_simulation_is_404() throws Exception {
    mockMvc
        .perform(
            post(BACKTESTS, "00000000-0000-0000-0000-000000000099", 0)
                .contentType(APPLICATION_JSON)
                .content(BASE_REQUEST))
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Simulation not found"));
  }

  @ParameterizedTest
  @ValueSource(ints = {2, -1})
  void unknown_scenario_is_404(int pathIndex) throws Exception {
    backtest(pathIndex, BASE_REQUEST)
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Escenario no encontrado"));
  }

  private static String forStrategy(String strategyId, String parameters) {
    return withParameters(parameters).replace("\"ma-crossover\"", "\"" + strategyId + "\"");
  }

  // La primera línea con valor está en t = ventana (Donchian, sesiones anteriores) o en t =
  // ventana - 1 (medias, incluye t): la columna «warm-up» es ese primer índice con valor.
  @ParameterizedTest(name = "{0}")
  @CsvSource(
      delimiter = '|',
      value = {
        "ma-crossover      | SMA 7      | 6  | SMA 21     | 20",
        "donchian-breakout | Máximo 20  | 20 | Mínimo 10  | 10"
      })
  void runs_strategy_with_defaults(
      String strategyId, String firstLabel, int firstWarmUp, String secondLabel, int secondWarmUp)
      throws Exception {
    String body =
        bodyOf(
            backtest(forStrategy(strategyId, "{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.strategyId").value(strategyId))
                .andExpect(jsonPath("$.indicators.length()").value(2))
                .andExpect(jsonPath("$.indicators[0].label").value(firstLabel))
                .andExpect(jsonPath("$.indicators[1].label").value(secondLabel))
                .andExpect(jsonPath("$.indicators[0].values.length()").value(DAYS))
                .andExpect(jsonPath("$.indicators[1].values.length()").value(DAYS))
                .andExpect(
                    jsonPath("$.indicators[0].values[%d]", firstWarmUp - 1)
                        .value(Matchers.nullValue()))
                .andExpect(jsonPath("$.indicators[0].values[%d]", firstWarmUp).isNumber())
                .andExpect(
                    jsonPath("$.indicators[1].values[%d]", secondWarmUp - 1)
                        .value(Matchers.nullValue()))
                .andExpect(jsonPath("$.indicators[1].values[%d]", secondWarmUp).isNumber()));

    List<Object> trades = JsonPath.read(body, "$.trades");
    assertThat(trades).hasSize((Integer) JsonPath.read(body, "$.metrics.tradeCount"));
  }

  // Ventanas mínimas sobre 60 sesiones con volatilidad del 25 %: la semilla 42 da rupturas y
  // cruces.
  @ParameterizedTest(name = "{0}")
  @CsvSource(
      delimiter = '|',
      value = {
        "ma-crossover      | {\"shortWindow\":\"2\",\"longWindow\":\"3\"}",
        "donchian-breakout | {\"entryWindow\":\"2\",\"exitWindow\":\"2\"}"
      })
  void strategy_with_short_windows_lists_trades(String strategyId, String parameters)
      throws Exception {
    String body = bodyOf(backtest(forStrategy(strategyId, parameters)).andExpect(status().isOk()));

    List<Map<String, Object>> trades = JsonPath.read(body, "$.trades");
    assertThat(trades).isNotEmpty().hasSize((Integer) JsonPath.read(body, "$.metrics.tradeCount"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"donchian-breakout", "buy-the-dip", "weekday"})
  void same_strategy_request_returns_identical_body(String strategyId) throws Exception {
    String request = forStrategy(strategyId, "{}");

    String first = bodyOf(backtest(request).andExpect(status().isOk()));
    String second = bodyOf(backtest(request).andExpect(status().isOk()));

    assertThat(second).isEqualTo(first);
  }

  @ParameterizedTest(name = "{0}={1}")
  @CsvSource(
      delimiter = '|',
      value = {
        "entryWindow | 251 | Debe estar entre 2 y 250",
        "exitWindow  | 1   | Debe estar entre 2 y 250",
        "exitWindow  | abc | Debe ser un número entero",
        "entryWindow | 60  | No hay suficientes sesiones para esta ventana",
        "exitWindow  | 60  | No hay suficientes sesiones para esta ventana"
      })
  void rejects_invalid_donchian_window(String parameter, String value, String detail)
      throws Exception {
    backtest(forStrategy("donchian-breakout", "{\"" + parameter + "\":\"" + value + "\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(INVALID_PARAMETERS))
        .andExpect(jsonPath("$.parameter").value(parameter))
        .andExpect(jsonPath("$.detail").value(detail));
  }

  @Test
  void runs_buy_the_dip_with_defaults() throws Exception {
    String body =
        bodyOf(
            backtest(forStrategy("buy-the-dip", "{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.strategyId").value("buy-the-dip"))
                .andExpect(jsonPath("$.indicators.length()").value(1))
                .andExpect(jsonPath("$.indicators[0].label").value("Máximo 252"))
                .andExpect(jsonPath("$.indicators[0].values.length()").value(DAYS))
                .andExpect(jsonPath("$.indicators[0].values[0]").isNumber()));

    int tradeCount = JsonPath.read(body, "$.metrics.tradeCount");
    List<Map<String, Object>> trades = JsonPath.read(body, "$.trades");
    assertThat(tradeCount).isLessThanOrEqualTo(1);
    assertThat(trades).hasSize(tradeCount);
    assertThat(trades).allSatisfy(trade -> assertThat(trade).containsEntry("closedAtEnd", true));
  }

  @ParameterizedTest(name = "{0}={1}")
  @CsvSource(
      delimiter = '|',
      value = {
        "drawdown   | 0.009 | Debe estar entre 1 % y 90 %",
        "drawdown   | 0.91  | Debe estar entre 1 % y 90 %",
        "drawdown   | abc   | Debe ser un número",
        "peakWindow | 19    | Debe estar entre 20 y 1260",
        "peakWindow | 1261  | Debe estar entre 20 y 1260"
      })
  void rejects_invalid_buy_the_dip_parameter(String parameter, String value, String detail)
      throws Exception {
    backtest(forStrategy("buy-the-dip", "{\"" + parameter + "\":\"" + value + "\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(INVALID_PARAMETERS))
        .andExpect(jsonPath("$.parameter").value(parameter))
        .andExpect(jsonPath("$.detail").value(detail));
  }

  private List<Map<String, Object>> weekdayTrades(String parameters) throws Exception {
    String body = bodyOf(backtest(forStrategy("weekday", parameters)).andExpect(status().isOk()));
    return JsonPath.read(body, "$.trades");
  }

  private static DayOfWeek dayOf(Map<String, Object> trade, String field) {
    return LocalDate.parse((String) trade.get(field)).getDayOfWeek();
  }

  // Las 60 velas van del lunes 2026-01-05 al viernes 2026-03-27: startDate no genera vela.
  @ParameterizedTest(name = "{0}")
  @CsvSource(
      delimiter = '|',
      value = {
        "{}                                      | MONDAY | FRIDAY | 12 | 2026-01-05 "
            + "| 2026-01-09 | 2026-03-23 | 2026-03-27",
        "{\"buyDay\":\"Viernes\",\"sellDay\":\"Lunes\"} | FRIDAY | MONDAY | 11 | 2026-01-09 "
            + "| 2026-01-12 | 2026-03-20 | 2026-03-23"
      })
  void weekday_trades_every_week_between_the_chosen_days(
      String parameters,
      DayOfWeek buyDay,
      DayOfWeek sellDay,
      int tradeCount,
      String firstEntry,
      String firstExit,
      String lastEntry,
      String lastExit)
      throws Exception {
    List<Map<String, Object>> trades = weekdayTrades(parameters);

    assertThat(trades)
        .hasSize(tradeCount)
        .allSatisfy(trade -> {
          assertThat(dayOf(trade, "entryDate")).isEqualTo(buyDay);
          assertThat(dayOf(trade, "exitDate")).isEqualTo(sellDay);
          assertThat(trade).containsEntry("closedAtEnd", false);
        });
    assertThat(trades.getFirst())
        .containsEntry("entryDate", firstEntry)
        .containsEntry("exitDate", firstExit);
    assertThat(trades.getLast())
        .containsEntry("entryDate", lastEntry)
        .containsEntry("exitDate", lastExit);
  }

  @Test
  void weekday_has_no_indicators() throws Exception {
    backtest(forStrategy("weekday", "{}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.strategyId").value("weekday"))
        .andExpect(jsonPath("$.indicators").isEmpty());
  }

  @Test
  void weekday_trades_at_the_session_close() throws Exception {
    List<Map<String, Object>> candles = JsonPath.read(simulation, "$.paths[0].candles");
    Map<Object, Object> closes =
        candles.stream().collect(Collectors.toMap(c -> c.get("date"), c -> c.get("close")));

    assertThat(weekdayTrades("{}"))
        .isNotEmpty()
        .allSatisfy(trade -> {
          assertThat(trade.get("entryPrice")).isEqualTo(closes.get(trade.get("entryDate")));
          assertThat(trade.get("exitPrice")).isEqualTo(closes.get(trade.get("exitDate")));
        });
  }

  @ParameterizedTest(name = "{0}={1}")
  @CsvSource(
      delimiter = '|',
      value = {
        "sellDay | Lunes   | El día de venta debe ser distinto del de compra",
        "buyDay  | Domingo | Valor no permitido. Opciones: Lunes, Martes, Miércoles, Jueves, Viernes"
      })
  void rejects_invalid_weekday_parameter(String parameter, String value, String detail)
      throws Exception {
    backtest(forStrategy("weekday", "{\"" + parameter + "\":\"" + value + "\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(INVALID_PARAMETERS))
        .andExpect(jsonPath("$.parameter").value(parameter))
        .andExpect(jsonPath("$.detail").value(detail));
  }
}
