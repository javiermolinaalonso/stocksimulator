package com.simulator.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.simulator.support.OfflineMarketData;
import com.simulator.support.TestMarketData;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// OfflineMarketData para importar un ticker real sin red; las simuladas no la usan.
@SpringBootTest
@AutoConfigureMockMvc
@Import(OfflineMarketData.class)
class StatisticsControllerTest {

  private static final String SIMULATIONS = "/api/v1/simulations";
  private static final String PATH_STATISTICS =
      "/api/v1/simulations/{id}/paths/{pathIndex}/statistics";
  private static final String MEAN_STATISTICS = "/api/v1/simulations/{id}/statistics";
  private static final String UNKNOWN_ID = "00000000-0000-0000-0000-000000000099";
  private static final String MEMORY_RETURNS = "$.sections[1].correlograms[0]";
  private static final List<String> SECTION_IDS =
      List.of("distribution", "memory", "leverage", "gaps-volume");

  @Autowired private MockMvc mockMvc;

  private String simulationId;

  @BeforeEach
  void createSimulation() throws Exception {
    simulationId = simulate(2, 60);
  }

  private String simulate(int paths, int days) throws Exception {
    String request =
        """
        {"ticker":"STAT","startDate":"2026-01-02","days":%d,"paths":%d,"seed":42,\
        "initialPrice":100.0,"model":{"modelId":"gbm",\
        "parameters":{"annualDrift":"0.08","annualVolatility":"0.25"}}}
        """
            .formatted(days, paths);
    return createdId(
        mockMvc.perform(post(SIMULATIONS).contentType(APPLICATION_JSON).content(request)));
  }

  private String importTicker(String ticker) throws Exception {
    String request =
        """
        {"ticker":"%s","from":"%s","to":"%s"}
        """
            .formatted(ticker, TestMarketData.FROM, TestMarketData.TO);
    return createdId(
        mockMvc.perform(
            post("/api/v1/ticker-imports").contentType(APPLICATION_JSON).content(request)));
  }

  private String createdId(ResultActions result) throws Exception {
    return JsonPath.read(bodyOf(result.andExpect(status().isCreated())), "$.id");
  }

  private ResultActions pathStatistics(String id, int pathIndex) throws Exception {
    return mockMvc.perform(get(PATH_STATISTICS, id, pathIndex));
  }

  private ResultActions meanStatistics(String id) throws Exception {
    return mockMvc.perform(get(MEAN_STATISTICS, id));
  }

  private static String bodyOf(ResultActions result) throws Exception {
    return result.andReturn().getResponse().getContentAsString();
  }

  private String okBody(ResultActions result) throws Exception {
    return bodyOf(
        result
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON)));
  }

  // El motor arranca en el siguiente día hábil tras startDate, no en startDate.
  private String firstCandleDate(String id) throws Exception {
    return JsonPath.read(
        okBody(mockMvc.perform(get(SIMULATIONS + "/{id}", id))), "$.paths[0].candles[0].date");
  }

  @Test
  void path_report() throws Exception {
    String firstDate = firstCandleDate(simulationId);
    String body =
        okBody(
            pathStatistics(simulationId, 0)
                .andExpect(jsonPath("$.id").value(simulationId))
                .andExpect(jsonPath("$.ticker").value("STAT"))
                .andExpect(jsonPath("$.source").value("SIMULATED"))
                .andExpect(jsonPath("$.firstDate").value(firstDate))
                .andExpect(jsonPath("$.lastDate").isString())
                .andExpect(jsonPath("$.sessions").value(60))
                .andExpect(jsonPath("$.returns").value(59))
                .andExpect(jsonPath("$.pathCount").value(2))
                .andExpect(jsonPath("$.pathIndex").value(0))
                .andExpect(jsonPath("$.shortSample").value(true))
                .andExpect(jsonPath("$.reliableReturns").value(1260))
                .andExpect(jsonPath("$.sections[0].metrics.length()").value(7))
                .andExpect(jsonPath("$.sections[0].metrics[0].id").value("annualized-mean"))
                .andExpect(jsonPath("$.sections[0].metrics[0].unit").value("FRACTION"))
                .andExpect(jsonPath("$.sections[0].metrics[0].value").isNumber())
                .andExpect(jsonPath("$.sections[0].histograms[0].id").value("returns"))
                .andExpect(jsonPath("$.sections[0].histograms[0].bins").isNotEmpty())
                .andExpect(jsonPath(MEMORY_RETURNS + ".id").value("returns"))
                .andExpect(jsonPath(MEMORY_RETURNS + ".band").isNumber())
                .andExpect(jsonPath(MEMORY_RETURNS + ".points.length()").value(20))
                .andExpect(jsonPath("$.sections[2].correlograms[0].points.length()").value(10)));

    List<String> ids = JsonPath.read(body, "$.sections[*].id");
    assertThat(ids).containsExactlyElementsOf(SECTION_IDS);
    Map<String, Object> leverage = JsonPath.read(body, "$.sections[2].correlograms[0]");
    assertThat(leverage).containsEntry("band", null);
  }

  @Test
  void another_path() throws Exception {
    String first = okBody(pathStatistics(simulationId, 0));
    String second =
        okBody(pathStatistics(simulationId, 1).andExpect(jsonPath("$.pathIndex").value(1)));

    List<Object> firstSections = JsonPath.read(first, "$.sections");
    List<Object> secondSections = JsonPath.read(second, "$.sections");
    assertThat(secondSections).isNotEqualTo(firstSections);
  }

  @Test
  void mean_report() throws Exception {
    String body =
        okBody(
            meanStatistics(simulationId)
                .andExpect(jsonPath("$.returns").value(59))
                .andExpect(jsonPath("$.sessions").value(60))
                .andExpect(jsonPath("$.pathCount").value(2)));

    Map<String, Object> report = JsonPath.read(body, "$");
    assertThat(report).containsEntry("pathIndex", null);
    List<String> ids = JsonPath.read(body, "$.sections[*].id");
    assertThat(ids).containsExactlyElementsOf(SECTION_IDS);
  }

  @Test
  void long_series_is_not_a_short_sample() throws Exception {
    String id = simulate(1, 1261);

    pathStatistics(id, 0)
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.returns").value(1260))
        .andExpect(jsonPath("$.shortSample").value(false));
  }

  // n = 9: el retardo k necesita n − k ≥ 5 pares, así que solo 1..4 son calculables (CA-9).
  @Test
  void short_series_has_null_lags() throws Exception {
    String body =
        okBody(pathStatistics(simulate(1, 10), 0).andExpect(jsonPath("$.returns").value(9)));

    List<Integer> lags = JsonPath.read(body, MEMORY_RETURNS + ".points[*].lag");
    List<Object> values = JsonPath.read(body, MEMORY_RETURNS + ".points[*].value");
    assertThat(lags).containsExactlyElementsOf(IntStream.rangeClosed(1, 20).boxed().toList());
    assertThat(values.subList(0, 4))
        .allSatisfy(value -> assertThat(value).isInstanceOf(Number.class));
    assertThat(values.subList(4, 20)).hasSize(16).containsOnlyNulls();
  }

  @Test
  void unknown_simulation_is_404_for_a_path() throws Exception {
    pathStatistics(UNKNOWN_ID, 0)
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Simulation not found"));
  }

  @Test
  void unknown_simulation_is_404_for_the_mean() throws Exception {
    meanStatistics(UNKNOWN_ID)
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Simulation not found"));
  }

  @ParameterizedTest
  @ValueSource(ints = {2, -1})
  void unknown_path_is_404(int pathIndex) throws Exception {
    pathStatistics(simulationId, pathIndex)
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Escenario no encontrado"));
  }

  @Test
  void same_request_returns_identical_body() throws Exception {
    assertThat(okBody(pathStatistics(simulationId, 1)))
        .isEqualTo(okBody(pathStatistics(simulationId, 1)));
    assertThat(okBody(meanStatistics(simulationId)))
        .isEqualTo(okBody(meanStatistics(simulationId)));
  }

  // Un ticker real (AAPL grabado: 4 sesiones) pasa por las mismas rutas y el mismo contrato; con un
  // solo camino, la media coincide con el camino 0.
  @Test
  void real_ticker_reports_like_a_simulated_one() throws Exception {
    String id = importTicker("STATS");

    String path =
        okBody(
            pathStatistics(id, 0)
                .andExpect(jsonPath("$.source").value("TWELVE_DATA"))
                .andExpect(jsonPath("$.ticker").value("STATS"))
                .andExpect(jsonPath("$.firstDate").value(TestMarketData.FROM.toString()))
                .andExpect(jsonPath("$.lastDate").value(TestMarketData.TO.toString()))
                .andExpect(jsonPath("$.sessions").value(4))
                .andExpect(jsonPath("$.returns").value(3))
                .andExpect(jsonPath("$.pathCount").value(1))
                .andExpect(jsonPath("$.pathIndex").value(0))
                .andExpect(jsonPath("$.shortSample").value(true)));
    String mean = okBody(meanStatistics(id));

    List<String> ids = JsonPath.read(path, "$.sections[*].id");
    assertThat(ids).containsExactlyElementsOf(SECTION_IDS);
    List<Object> pathSections = JsonPath.read(path, "$.sections");
    List<Object> meanSections = JsonPath.read(mean, "$.sections");
    assertThat(meanSections).isEqualTo(pathSections);
  }
}
