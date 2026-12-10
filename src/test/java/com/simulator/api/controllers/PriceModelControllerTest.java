package com.simulator.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.strategy.StrategyDescriptor;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class PriceModelControllerTest {

  @Autowired private MockMvc mockMvc;

  @Autowired private PriceModels models;

  private String body() throws Exception {
    return mockMvc
        .perform(get("/api/v1/price-models"))
        .andExpect(status().isOk())
        .andReturn()
        .getResponse()
        .getContentAsString();
  }

  @Test
  void lists_geometric_brownian_motion_first_and_the_gjr_garch_second() throws Exception {
    mockMvc
        .perform(get("/api/v1/price-models"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$.length()").value(2))
        .andExpect(jsonPath("$[0].id").value("gbm"))
        .andExpect(jsonPath("$[0].name").value("Browniano geométrico"))
        .andExpect(jsonPath("$[0].parameters.length()").value(2))
        .andExpect(jsonPath("$[1].id").value("gjr-garch-t"))
        .andExpect(jsonPath("$[1].name").value("GJR-GARCH (t de Student)"))
        .andExpect(jsonPath("$[1].parameters.length()").value(6));
  }

  @ParameterizedTest(name = "{1}")
  @CsvSource({
    "0, annualDrift, Deriva anual, PERCENT, 0.08, -1.0, 1.0",
    "1, longRunVolatility, Volatilidad a largo plazo, PERCENT, 0.25, 0.01, 2.0",
    "2, alpha, α (reacción), DECIMAL, 0.05, 0.0, 1.0",
    "3, beta, β (persistencia), DECIMAL, 0.88, 0.0, 1.0",
    "4, gamma, γ (asimetría), DECIMAL, 0.06, 0.0, 1.0",
    "5, degreesOfFreedom, ν (grados de libertad), DECIMAL, 7.0, 2.0, 100.0"
  })
  void exposes_the_gjr_garch_parameters_in_order(
      int index,
      String name,
      String label,
      String type,
      String defaultValue,
      double min,
      double max)
      throws Exception {
    String parameter = "$[1].parameters[" + index + "]";

    mockMvc
        .perform(get("/api/v1/price-models"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(parameter + ".name").value(name))
        .andExpect(jsonPath(parameter + ".label").value(label))
        .andExpect(jsonPath(parameter + ".type").value(type))
        .andExpect(jsonPath(parameter + ".defaultValue").value(defaultValue))
        .andExpect(jsonPath(parameter + ".min").value(min))
        .andExpect(jsonPath(parameter + ".max").value(max))
        .andExpect(jsonPath(parameter + ".options").isEmpty());
  }

  @ParameterizedTest(name = "{1}")
  @CsvSource({
    "0, annualDrift, Deriva anual, 0.08, -1.0, 1.0",
    "1, annualVolatility, Volatilidad anual, 0.25, 0.0, 2.0"
  })
  void exposes_percent_parameters_as_fractions(
      int index, String name, String label, String defaultValue, double min, double max)
      throws Exception {
    String parameter = "$[0].parameters[" + index + "]";

    mockMvc
        .perform(get("/api/v1/price-models"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(parameter + ".name").value(name))
        .andExpect(jsonPath(parameter + ".label").value(label))
        .andExpect(jsonPath(parameter + ".type").value("PERCENT"))
        .andExpect(jsonPath(parameter + ".defaultValue").value(defaultValue))
        .andExpect(jsonPath(parameter + ".min").value(min))
        .andExpect(jsonPath(parameter + ".max").value(max))
        .andExpect(jsonPath(parameter + ".options").isEmpty());
  }

  @Test
  void publishes_percent_parameters_with_exactly_the_contract_keys() throws Exception {
    Map<String, Object> drift = JsonPath.read(body(), "$[0].parameters[0]");

    assertThat(drift)
        .containsOnlyKeys("name", "label", "type", "defaultValue", "min", "max", "options");
    assertThat(drift.get("defaultValue")).isInstanceOf(String.class);
    assertThat(drift.get("min")).isEqualTo(-1.0);
    assertThat(drift.get("max")).isEqualTo(1.0);
  }

  @Test
  void lists_every_registered_model_in_order() throws Exception {
    List<String> registeredIds = models.descriptors().stream().map(StrategyDescriptor::id).toList();

    List<String> listedIds = JsonPath.read(body(), "$[*].id");

    assertThat(listedIds).isNotEmpty().containsExactlyElementsOf(registeredIds);
  }
}
