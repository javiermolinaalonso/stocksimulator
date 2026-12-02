package com.simulator.api.controllers;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SimulationControllerTest {

  private static final String VALID_REQUEST =
      """
      {
        "ticker": "ACME",
        "startDate": "2026-01-02",
        "days": 3,
        "paths": 2,
        "seed": 42,
        "initialPrice": 100.0,
        "annualDrift": 0.08,
        "annualVolatility": 0.25
      }
      """;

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
  void creates_a_full_trading_year_by_default() throws Exception {
    String request =
        """
        {
          "ticker": "YEAR",
          "startDate": "2026-01-02",
          "seed": 7,
          "initialPrice": 100.0,
          "annualDrift": 0.08,
          "annualVolatility": 0.25
        }
        """;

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
          "annualDrift": 0.0,
          "annualVolatility": 0.2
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

  @Test
  void returns_404_for_an_unknown_simulation() throws Exception {
    mockMvc
        .perform(get("/api/v1/simulations/{id}", "00000000-0000-0000-0000-000000000099"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.title").value("Simulation not found"));
  }
}
