package com.simulator.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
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
import com.simulator.support.TestMarketData;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
class OptionChainControllerTest {

  private static final String SIMULATIONS = "/api/v1/simulations";
  private static final String CHAIN = "/api/v1/simulations/{id}/paths/{pathIndex}/option-chain";
  private static final String UNKNOWN_ID = "00000000-0000-0000-0000-000000000099";
  private static final String CHAIN_TITLE = "Cadena de opciones no disponible";
  private static final String SATURDAY = "2026-03-07";
  private static final String[] CONTRACT_FIELDS = {
    "bid",
    "mid",
    "ask",
    "impliedVolatility",
    "delta",
    "gamma",
    "theta",
    "vega",
    "volume",
    "openInterest"
  };

  private static final int SESSION_INDEX = 260;

  @Autowired private MockMvc mockMvc;
  @Autowired private SimulationService simulations;

  private String simulationId;
  private String simulationBody;
  private String session;

  @BeforeEach
  void createSimulation() throws Exception {
    String request =
        """
        {"ticker":"CHAIN","startDate":"2026-01-02","days":300,"paths":2,"seed":42,\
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
    simulationBody = simulationBody();
    session = candleDate(1, SESSION_INDEX);
  }

  private String simulationBody() throws Exception {
    return bodyOf(
        mockMvc.perform(get(SIMULATIONS + "/{id}", simulationId)).andExpect(status().isOk()));
  }

  private String candleDate(int pathIndex, int candleIndex) {
    return JsonPath.read(
        simulationBody, "$.paths[" + pathIndex + "].candles[" + candleIndex + "].date");
  }

  private ResultActions chain(String id, int pathIndex, String sessionDate) throws Exception {
    return mockMvc.perform(get(CHAIN, id, pathIndex).param("session", sessionDate));
  }

  private ResultActions chainWithExpiry(String expiry) throws Exception {
    return mockMvc.perform(
        get(CHAIN, simulationId, 1).param("session", session).param("expiry", expiry));
  }

  private String okBody(ResultActions result) throws Exception {
    return bodyOf(
        result
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON)));
  }

  private static String bodyOf(ResultActions result) throws Exception {
    return result.andReturn().getResponse().getContentAsString();
  }

  private String listBody() throws Exception {
    return bodyOf(mockMvc.perform(get(SIMULATIONS)).andExpect(status().isOk()));
  }

  @Test
  void returns_the_chain_of_a_session() throws Exception {
    Number close = JsonPath.read(simulationBody, "$.paths[1].candles[260].close");

    String body =
        okBody(
            chain(simulationId, 1, session)
                .andExpect(jsonPath("$.simulationId").value(simulationId))
                .andExpect(
                    jsonPath("$.ticker").value(JsonPath.<String>read(simulationBody, "$.ticker")))
                .andExpect(jsonPath("$.pathIndex").value(1))
                .andExpect(jsonPath("$.session").value(session))
                .andExpect(jsonPath("$.riskFreeRate").value(0.04))
                .andExpect(jsonPath("$.expiries[0].tenor").value("ZERO_DTE"))
                .andExpect(jsonPath("$.expiries[0].daysToExpiry").value(0))
                .andExpect(jsonPath("$.expiries[0].expiry").value(session)));

    Number spot = JsonPath.read(body, "$.spot");
    assertThat(spot.doubleValue()).isEqualTo(close.doubleValue());
    List<String> tenors = JsonPath.read(body, "$.expiries[*].tenor");
    assertThat(tenors).contains("MONTHLY", "QUARTERLY");
    List<Map<String, Map<String, Object>>> strikes =
        JsonPath.read(body, "$.expiries[*].strikes[*]");
    assertThat(strikes).isNotEmpty();
    assertThat(strikes)
        .allSatisfy(strike -> {
          assertThat(strike.get("call")).containsKeys(CONTRACT_FIELDS);
          assertThat(strike.get("put")).containsKeys(CONTRACT_FIELDS);
        });
  }

  @Test
  void quotes_are_consistent() throws Exception {
    String body = okBody(chain(simulationId, 1, session));

    List<Map<String, Object>> contracts = new ArrayList<>();
    contracts.addAll(JsonPath.read(body, "$.expiries[*].strikes[*].call"));
    contracts.addAll(JsonPath.read(body, "$.expiries[*].strikes[*].put"));
    assertThat(contracts).isNotEmpty();
    assertThat(contracts)
        .allSatisfy(contract -> {
          double bid = ((Number) contract.get("bid")).doubleValue();
          double mid = ((Number) contract.get("mid")).doubleValue();
          double ask = ((Number) contract.get("ask")).doubleValue();
          assertThat(bid).isGreaterThanOrEqualTo(0.0);
          assertThat(mid).isGreaterThanOrEqualTo(bid);
          assertThat(ask).isGreaterThanOrEqualTo(mid);
          assertThat(contract.get("volume")).isInstanceOfAny(Integer.class, Long.class);
          assertThat(contract.get("openInterest")).isInstanceOfAny(Integer.class, Long.class);
          assertThat(((Number) contract.get("volume")).longValue()).isNotNegative();
          assertThat(((Number) contract.get("openInterest")).longValue()).isNotNegative();
        });
    List<Object> expiries = JsonPath.read(body, "$.expiries");
    for (int i = 0; i < expiries.size(); i++) {
      List<Number> strikes = JsonPath.read(body, "$.expiries[" + i + "].strikes[*].strike");
      assertThat(strikes).hasSizeGreaterThan(1);
      for (int j = 1; j < strikes.size(); j++) {
        assertThat(strikes.get(j).doubleValue()).isGreaterThan(strikes.get(j - 1).doubleValue());
      }
    }
  }

  @Test
  void same_request_same_body() throws Exception {
    String first = okBody(chain(simulationId, 1, session));

    assertThat(okBody(chain(simulationId, 1, session))).isEqualTo(first);
    okBody(chain(simulationId, 1, candleDate(1, 255)));
    okBody(chain(simulationId, 1, candleDate(1, 270)));
    okBody(chain(simulationId, 1, candleDate(1, 280)));
    okBody(chain(simulationId, 0, candleDate(0, 265)));
    assertThat(okBody(chain(simulationId, 1, session))).isEqualTo(first);
  }

  @Test
  void filters_one_expiry() throws Exception {
    String full = okBody(chain(simulationId, 1, session));
    String expiry = JsonPath.read(full, "$.expiries[1].expiry");

    String filtered = okBody(chainWithExpiry(expiry));

    List<Object> expiries = JsonPath.read(filtered, "$.expiries");
    Object expected = JsonPath.read(full, "$.expiries[1]");
    assertThat(expiries).hasSize(1);
    assertThat(expiries.getFirst()).isEqualTo(expected);
  }

  @Test
  void rejects_an_expiry_that_is_not_listed() throws Exception {
    chainWithExpiry(SATURDAY)
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Parámetros de opción no válidos"))
        .andExpect(jsonPath("$.detail").value(containsString(SATURDAY)));
  }

  // 2026-01-04 es domingo; 2027-12-31 es posterior a la última de las 300 velas.
  @ParameterizedTest
  @ValueSource(strings = {SATURDAY, "2026-01-04", "2027-12-31"})
  void rejects_dates_that_are_not_sessions(String date) throws Exception {
    chain(simulationId, 1, date)
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(CHAIN_TITLE))
        .andExpect(jsonPath("$.parameter").value("session"))
        .andExpect(jsonPath("$.detail").value(containsString(date)));
  }

  @Test
  void unknown_simulation_is_404() throws Exception {
    chain(UNKNOWN_ID, 1, session)
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Simulation not found"));
  }

  @Test
  void unknown_path_is_404() throws Exception {
    chain(simulationId, 2, session)
        .andExpect(status().isNotFound())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Escenario no encontrado"));
  }

  // La fuente falsa solo da 4 sesiones, así que el ticker real largo se guarda con el servicio.
  @Test
  void imported_ticker_returns_the_same_format() throws Exception {
    List<Candle> candles =
        simulations.findById(UUID.fromString(simulationId)).paths().get(1).candles();
    SimulationResult imported =
        simulations.storeImported(
            TestMarketData.imported(TestMarketData.id(70), "CHAINREAL", candles));

    chain(imported.id().toString(), 0, candleDate(1, SESSION_INDEX))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
        .andExpect(jsonPath("$.simulationId").value(imported.id().toString()))
        .andExpect(jsonPath("$.ticker").value("CHAINREAL"))
        .andExpect(jsonPath("$.pathIndex").value(0))
        .andExpect(jsonPath("$.session").value(session))
        .andExpect(jsonPath("$.spot").isNumber())
        .andExpect(jsonPath("$.riskFreeRate").value(0.04))
        .andDo(result -> {
          String body = result.getResponse().getContentAsString();
          List<Map<String, Map<String, Object>>> strikes =
              JsonPath.read(body, "$.expiries[*].strikes[*]");
          assertThat(strikes).isNotEmpty();
          assertThat(strikes)
              .allSatisfy(strike -> {
                assertThat(strike.get("call")).containsKeys(CONTRACT_FIELDS);
                assertThat(strike.get("put")).containsKeys(CONTRACT_FIELDS);
              });
        });
  }

  @Test
  void short_history_is_400_session() throws Exception {
    String request =
        """
        {"ticker":"CHAINIMP","from":"%s","to":"%s"}
        """
            .formatted(TestMarketData.FROM, TestMarketData.TO);
    String importedId =
        JsonPath.read(
            bodyOf(
                mockMvc
                    .perform(
                        post("/api/v1/ticker-imports")
                            .contentType(APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isCreated())),
            "$.id");

    chain(importedId, 0, TestMarketData.FROM.toString())
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(CHAIN_TITLE))
        .andExpect(jsonPath("$.parameter").value("session"))
        .andExpect(jsonPath("$.detail").value(containsString("252")));

    chain(simulationId, 1, candleDate(1, 100))
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(CHAIN_TITLE))
        .andExpect(jsonPath("$.parameter").value("session"));
  }

  @Test
  void missing_or_malformed_dates_are_400() throws Exception {
    mockMvc.perform(get(CHAIN, simulationId, 1)).andExpect(status().isBadRequest());
    chain(simulationId, 1, "foo").andExpect(status().isBadRequest());
    chainWithExpiry("foo").andExpect(status().isBadRequest());
  }

  @Test
  void does_not_store_the_chain() throws Exception {
    String listBefore = listBody();

    String full = okBody(chain(simulationId, 1, session));
    okBody(chain(simulationId, 0, candleDate(0, 290)));
    okBody(chainWithExpiry(JsonPath.read(full, "$.expiries[1].expiry")));

    List<Object> before = JsonPath.read(listBefore, "$");
    List<Object> after = JsonPath.read(listBody(), "$");
    assertThat(after).hasSameSizeAs(before);
    assertThat(simulationBody()).isEqualTo(simulationBody);
  }
}
