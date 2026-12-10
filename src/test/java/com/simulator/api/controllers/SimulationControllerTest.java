package com.simulator.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.simulator.api.mappers.SimulationMapper;
import com.simulator.api.response.CandleDto;
import com.simulator.api.response.PathDto;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.support.TestSimulations;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class SimulationControllerTest {

  private static final String GBM_MODEL =
      """
      {"modelId":"gbm","parameters":{"annualDrift":"0.08","annualVolatility":"0.25"}}\
      """;

  private static final String GJR_MODEL = "{\"modelId\":\"gjr-garch-t\"}";

  private static final String VALID_REQUEST =
      """
      {
        "ticker": "ACME",
        "startDate": "2026-01-02",
        "days": 3,
        "paths": 2,
        "seed": 42,
        "initialPrice": 100.0,
        "model": %s
      }
      """
          .formatted(GBM_MODEL);

  @Autowired private MockMvc mockMvc;

  @Test
  void creates_and_retrieves_a_simulation() throws Exception {
    String body =
        mockMvc
            .perform(
                post("/api/v1/simulations").contentType(APPLICATION_JSON).content(VALID_REQUEST))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.ticker").value("ACME"))
            .andExpect(jsonPath("$.pathCount").value(2))
            .andExpect(jsonPath("$.paths.length()").value(2))
            .andExpect(jsonPath("$.paths[0].candles.length()").value(3))
            .andReturn()
            .getResponse()
            .getContentAsString();

    String id = JsonPath.read(body, "$.id");

    mockMvc
        .perform(get("/api/v1/simulations/{id}", id))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id))
        .andExpect(jsonPath("$.seed").value(42));
  }

  @Test
  void the_response_publishes_the_model_instead_of_drift_and_volatility() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/simulations")
                .contentType(APPLICATION_JSON)
                .content(VALID_REQUEST.replace("\"ACME\"", "\"MODELPUB\"")))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.model.id").value("gbm"))
        .andExpect(jsonPath("$.model.name").value("Browniano geométrico"))
        .andExpect(jsonPath("$.model.referenceVolatility").value(0.25))
        .andExpect(jsonPath("$.model.parameters.length()").value(2))
        .andExpect(jsonPath("$.model.parameters[0].name").value("annualDrift"))
        .andExpect(jsonPath("$.model.parameters[0].label").value("Deriva anual"))
        .andExpect(jsonPath("$.model.parameters[0].type").value("PERCENT"))
        .andExpect(jsonPath("$.model.parameters[0].value").value("0.08"))
        .andExpect(jsonPath("$.model.parameters[1].name").value("annualVolatility"))
        .andExpect(jsonPath("$.model.parameters[1].value").value("0.25"))
        .andExpect(jsonPath("$.annualDrift").doesNotExist())
        .andExpect(jsonPath("$.annualVolatility").doesNotExist());
  }

  @Test
  void a_stored_asset_returns_the_same_model_it_was_created_with() throws Exception {
    String request = VALID_REQUEST.replace("\"ACME\"", "\"MODELGET\"");
    String created = createdBody(request);
    String id = JsonPath.read(created, "$.id");

    String fetched =
        mockMvc
            .perform(get("/api/v1/simulations/{id}", id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.model.id").value("gbm"))
            .andExpect(jsonPath("$.model.referenceVolatility").value(0.25))
            .andExpect(jsonPath("$.model.parameters[0].value").value("0.08"))
            .andExpect(jsonPath("$.annualDrift").doesNotExist())
            .andExpect(jsonPath("$.annualVolatility").doesNotExist())
            .andReturn()
            .getResponse()
            .getContentAsString();

    assertThat((Object) JsonPath.read(fetched, "$.model"))
        .isEqualTo(JsonPath.read(created, "$.model"));
  }

  @Test
  void the_response_reports_the_canonical_values_and_reference_volatility_of_the_request()
      throws Exception {
    String request =
        request(
            "MODELCUSTOM",
            ",\"model\":{\"modelId\":\"gbm\",\"parameters\":{\"annualVolatility\":\"0.300\"}}");

    String body = createdBody(request);

    assertThat(((Number) JsonPath.read(body, "$.model.referenceVolatility")).doubleValue())
        .isEqualTo(0.3);
    assertThat((String) JsonPath.read(body, "$.model.parameters[0].value")).isEqualTo("0.08");
    assertThat((String) JsonPath.read(body, "$.model.parameters[1].value")).isEqualTo("0.3");
  }

  @Test
  void creates_a_full_trading_year_by_default() throws Exception {
    String request =
        """
        {
          "ticker": "YEAR",
          "startDate": "2026-01-02",
          "seed": 7,
          "initialPrice": 100.0,
          "model": %s
        }
        """
            .formatted(GBM_MODEL);

    mockMvc
        .perform(post("/api/v1/simulations").contentType(APPLICATION_JSON).content(request))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.pathCount").value(1))
        .andExpect(jsonPath("$.paths[0].candles.length()").value(252));
  }

  @Test
  void suffixes_a_duplicate_ticker() throws Exception {
    String request =
        VALID_REQUEST.replace("\"ACME\"", "\"DUPE\"").replace("\"days\": 3", "\"days\": 2");

    mockMvc
        .perform(post("/api/v1/simulations").contentType(APPLICATION_JSON).content(request))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.ticker").value("DUPE"));

    mockMvc
        .perform(post("/api/v1/simulations").contentType(APPLICATION_JSON).content(request))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.ticker").value("DUPE-001"));
  }

  @Test
  void lists_generated_simulations() throws Exception {
    String request = VALID_REQUEST.replace("\"ACME\"", "\"LIST\"");

    mockMvc
        .perform(post("/api/v1/simulations").contentType(APPLICATION_JSON).content(request))
        .andExpect(status().isCreated());

    mockMvc
        .perform(get("/api/v1/simulations"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$").isArray())
        .andExpect(jsonPath("$[?(@.ticker == 'LIST')]").isNotEmpty());
  }

  @Test
  void rejects_an_invalid_request() throws Exception {
    String invalid =
        """
        {
          "ticker": "",
          "startDate": "2026-01-02",
          "days": 0,
          "paths": 1,
          "seed": 1,
          "initialPrice": 100.0,
          "model": {"modelId": "gbm", "parameters": {"annualVolatility": "0.2"}}
        }
        """;

    mockMvc
        .perform(post("/api/v1/simulations").contentType(APPLICATION_JSON).content(invalid))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.title").value("Validation failed"))
        .andExpect(jsonPath("$.errors").isArray());
  }

  @Test
  void rejects_a_malformed_body() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/simulations").contentType(APPLICATION_JSON).content("{\"ticker\": []}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.title").value("Malformed request body"));
  }

  @Test
  void rejects_a_simulation_over_the_configured_limits() throws Exception {
    String tooManyPaths = VALID_REQUEST.replace("\"paths\": 2", "\"paths\": 101");

    mockMvc
        .perform(post("/api/v1/simulations").contentType(APPLICATION_JSON).content(tooManyPaths))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.title").value("Simulation limit exceeded"))
        .andExpect(jsonPath("$.detail").value("paths must be <= 100"));
  }

  private static String request(String ticker, String modelField) {
    return """
    {"ticker":"%s","startDate":"2026-01-02","days":5,"paths":3,"seed":42,\
    "initialPrice":100.0%s}
    """
        .formatted(ticker, modelField);
  }

  private String createdBody(String request) throws Exception {
    return mockMvc
        .perform(post("/api/v1/simulations").contentType(APPLICATION_JSON).content(request))
        .andExpect(status().isCreated())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  private ResultActions rejected(String modelField) throws Exception {
    return mockMvc
        .perform(
            post("/api/v1/simulations")
                .contentType(APPLICATION_JSON)
                .content(request("BADMODEL", modelField)))
        .andExpect(status().isBadRequest());
  }

  @Test
  void gbm_request_reproduces_the_engine_candles() throws Exception {
    SimulationConfig config =
        new SimulationConfig(
            "CATWO",
            TestSimulations.START,
            5,
            3,
            42L,
            100.0,
            PriceModels.standard()
                .settings("gbm", Map.of("annualDrift", "0.08", "annualVolatility", "0.25")));
    List<PathDto> expected =
        SimulationMapper.toResponse(
                TestSimulations.engine().simulate(TestSimulations.ID, config),
                PriceModels.standard())
            .paths();

    String body = createdBody(request("CATWO", ",\"model\":" + GBM_MODEL));

    assertThat((Integer) JsonPath.read(body, "$.paths.length()")).isEqualTo(3);
    for (PathDto path : expected) {
      for (int day = 0; day < 5; day++) {
        String candle = "$.paths[%d].candles[%d]".formatted(path.index(), day);
        CandleDto want = path.candles().get(day);
        assertThat((String) JsonPath.read(body, candle + ".date"))
            .isEqualTo(want.date().toString());
        assertThat(((Number) JsonPath.read(body, candle + ".open")).doubleValue())
            .isEqualTo(want.open());
        assertThat(((Number) JsonPath.read(body, candle + ".high")).doubleValue())
            .isEqualTo(want.high());
        assertThat(((Number) JsonPath.read(body, candle + ".low")).doubleValue())
            .isEqualTo(want.low());
        assertThat(((Number) JsonPath.read(body, candle + ".close")).doubleValue())
            .isEqualTo(want.close());
        assertThat(((Number) JsonPath.read(body, candle + ".volume")).longValue())
            .isEqualTo(want.volume());
      }
    }
  }

  @Test
  void omitting_model_gives_the_same_candles_as_default_gbm() throws Exception {
    String withModel = createdBody(request("CAWITH", ",\"model\":" + GBM_MODEL));
    String without = createdBody(request("CAWITHOUT", ""));

    Object expected = JsonPath.read(withModel, "$.paths");
    assertThat((Object) JsonPath.read(without, "$.paths")).isEqualTo(expected);
  }

  @Test
  void omitted_parameters_take_their_defaults() throws Exception {
    String withDefaults = createdBody(request("CAPARAMS", ",\"model\":{\"modelId\":\"gbm\"}"));
    String explicit = createdBody(request("CAEXPLICIT", ",\"model\":" + GBM_MODEL));

    Object expected = JsonPath.read(explicit, "$.paths");
    assertThat((Object) JsonPath.read(withDefaults, "$.paths")).isEqualTo(expected);
  }

  @Test
  void rejects_a_volatility_out_of_range() throws Exception {
    rejected(",\"model\":{\"modelId\":\"gbm\",\"parameters\":{\"annualVolatility\":\"2.5\"}}")
        .andExpect(jsonPath("$.title").value("Parámetros de estrategia no válidos"))
        .andExpect(jsonPath("$.parameter").value("annualVolatility"))
        .andExpect(jsonPath("$.detail").value("Debe estar entre 0 % y 200 %"));
  }

  @Test
  void rejects_an_unknown_model_parameter() throws Exception {
    rejected(",\"model\":{\"modelId\":\"gbm\",\"parameters\":{\"beta\":\"1\"}}")
        .andExpect(jsonPath("$.title").value("Parámetros de estrategia no válidos"))
        .andExpect(jsonPath("$.parameter").value("beta"))
        .andExpect(jsonPath("$.detail").value("Parámetro desconocido"));
  }

  @Test
  void rejects_a_non_numeric_model_parameter() throws Exception {
    rejected(",\"model\":{\"modelId\":\"gbm\",\"parameters\":{\"annualDrift\":\"alto\"}}")
        .andExpect(jsonPath("$.title").value("Parámetros de estrategia no válidos"))
        .andExpect(jsonPath("$.parameter").value("annualDrift"))
        .andExpect(jsonPath("$.detail").value("Debe ser un número"));
  }

  @Test
  void rejects_an_unknown_model() throws Exception {
    rejected(",\"model\":{\"modelId\":\"foo\"}")
        .andExpect(jsonPath("$.title").value("Modelo desconocido"));
  }

  @Test
  void rejects_a_blank_model_id() throws Exception {
    rejected(",\"model\":{\"modelId\":\"\"}")
        .andExpect(jsonPath("$.title").value("Validation failed"))
        .andExpect(jsonPath("$.errors").isArray());
  }

  @Test
  void a_gjr_garch_asset_publishes_its_model_and_returns_it_when_fetched() throws Exception {
    String created = createdBody(request("GJRPUB", ",\"model\":" + GJR_MODEL));

    assertThat((String) JsonPath.read(created, "$.model.id")).isEqualTo("gjr-garch-t");
    assertThat((String) JsonPath.read(created, "$.model.name"))
        .isEqualTo("GJR-GARCH (t de Student)");
    assertThat(((Number) JsonPath.read(created, "$.model.referenceVolatility")).doubleValue())
        .isEqualTo(0.25);
    List<Map<String, String>> parameters = JsonPath.read(created, "$.model.parameters");
    assertThat(parameters)
        .extracting(p -> p.get("name"), p -> p.get("type"), p -> p.get("value"))
        .containsExactly(
            tuple("annualDrift", "PERCENT", "0.08"),
            tuple("longRunVolatility", "PERCENT", "0.25"),
            tuple("alpha", "DECIMAL", "0.05"),
            tuple("beta", "DECIMAL", "0.88"),
            tuple("gamma", "DECIMAL", "0.06"),
            tuple("degreesOfFreedom", "DECIMAL", "7.0"));

    String id = JsonPath.read(created, "$.id");
    String fetched =
        mockMvc
            .perform(get("/api/v1/simulations/{id}", id))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat((Object) JsonPath.read(fetched, "$.model"))
        .isEqualTo(JsonPath.read(created, "$.model"));
  }

  @Test
  void the_same_gjr_garch_request_gives_the_same_candles() throws Exception {
    String first = createdBody(request("GJRONE", ",\"model\":" + GJR_MODEL));
    String second = createdBody(request("GJRTWO", ",\"model\":" + GJR_MODEL));

    Object expected = JsonPath.read(first, "$.paths");
    assertThat((Object) JsonPath.read(second, "$.paths")).isEqualTo(expected);
  }

  // Compartido con StrategySimulationControllerTest: mismos errores en todas las rutas (regla 14).
  static Stream<Arguments> invalidGjrParameters() {
    return Stream.of(
        Arguments.of(
            "{\"beta\":\"0.95\"}",
            "beta",
            "Con estos valores la volatilidad no se estabiliza: α + β + γ/2 debe ser menor que 1"),
        Arguments.of("{\"degreesOfFreedom\":\"2\"}", "degreesOfFreedom", "Debe ser mayor que 2"));
  }

  @ParameterizedTest(name = "{1}")
  @MethodSource("invalidGjrParameters")
  void rejects_gjr_garch_parameters_with_the_offending_field(
      String parameters, String field, String message) throws Exception {
    rejected(",\"model\":{\"modelId\":\"gjr-garch-t\",\"parameters\":" + parameters + "}")
        .andExpect(jsonPath("$.title").value("Parámetros de estrategia no válidos"))
        .andExpect(jsonPath("$.parameter").value(field))
        .andExpect(jsonPath("$.detail").value(message));
  }

  @Test
  void returns_404_for_an_unknown_simulation() throws Exception {
    mockMvc
        .perform(get("/api/v1/simulations/{id}", "00000000-0000-0000-0000-000000000099"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.title").value("Simulation not found"));
  }
}
