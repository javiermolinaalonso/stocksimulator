package com.simulator.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.simulator.domain.engine.AssetProfile;
import com.simulator.domain.engine.AssetProfiles;
import com.simulator.domain.engine.PriceModels;
import com.simulator.domain.strategy.StrategyDescriptor;
import java.util.LinkedHashMap;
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

  @Autowired private AssetProfiles assetProfiles;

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

  private static final List<String> PROFILE_IDS =
      List.of("global-index", "sector-index", "large-cap", "small-cap");

  private static final List<String> GJR_NAMES =
      List.of("annualDrift", "longRunVolatility", "alpha", "beta", "gamma", "degreesOfFreedom");

  private static Map<String, String> valuesByName(Object profile) {
    List<Map<String, Object>> values = JsonPath.read(profile, "$.values");
    Map<String, String> byName = new LinkedHashMap<>();
    values.forEach(value -> byName.put((String) value.get("name"), (String) value.get("value")));
    return byName;
  }

  private Map<String, String> profileValues(int model, int profile) throws Exception {
    Object json = JsonPath.read(body(), "$[" + model + "].profiles[" + profile + "]");
    return valuesByName(json);
  }

  @ParameterizedTest(name = "model {0}")
  @CsvSource({"0", "1"})
  void publishes_the_profiles_of_every_model_in_order(int model) throws Exception {
    String profile = "$[" + model + "].profiles[*]";

    List<String> ids = JsonPath.read(body(), profile + ".id");
    List<String> names = JsonPath.read(body(), profile + ".name");

    assertThat(ids).containsExactlyElementsOf(PROFILE_IDS);
    assertThat(names)
        .containsExactly(
            "Índice global",
            "Índice sectorial",
            "Acción de gran capitalización",
            "Acción de pequeña capitalización");
  }

  @Test
  void every_model_publishes_large_cap_as_the_default_profile() throws Exception {
    List<String> defaults = JsonPath.read(body(), "$[*].defaultProfileId");

    assertThat(defaults).containsExactly("large-cap", "large-cap");
  }

  @ParameterizedTest(name = "profile {0}")
  @CsvSource({
    "0, 0.07, 0.15",
    "1, 0.08, 0.2",
    "2, 0.08, 0.25",
    "3, 0.1, 0.4",
  })
  void gbm_profiles_hold_drift_and_volatility(int index, String drift, String volatility)
      throws Exception {
    String profile = "$[0].profiles[" + index + "]";

    mockMvc
        .perform(get("/api/v1/price-models"))
        .andExpect(jsonPath(profile + ".values.length()").value(2))
        .andExpect(jsonPath(profile + ".values[0].name").value("annualDrift"))
        .andExpect(jsonPath(profile + ".values[0].label").value("Deriva anual"))
        .andExpect(jsonPath(profile + ".values[0].type").value("PERCENT"))
        .andExpect(jsonPath(profile + ".values[0].value").value(drift))
        .andExpect(jsonPath(profile + ".values[1].name").value("annualVolatility"))
        .andExpect(jsonPath(profile + ".values[1].label").value("Volatilidad anual"))
        .andExpect(jsonPath(profile + ".values[1].type").value("PERCENT"))
        .andExpect(jsonPath(profile + ".values[1].value").value(volatility));
  }

  @ParameterizedTest(name = "profile {0}")
  @CsvSource({
    "0, 0.07, 0.15, 0.03, 0.9, 0.1, 10.0",
    "1, 0.08, 0.2, 0.04, 0.89, 0.08, 8.0",
    "2, 0.08, 0.25, 0.05, 0.88, 0.06, 7.0",
    "3, 0.1, 0.4, 0.08, 0.85, 0.04, 6.0",
  })
  void gjr_garch_profiles_hold_the_six_values(
      int index,
      String drift,
      String longRunVolatility,
      String alpha,
      String beta,
      String gamma,
      String degreesOfFreedom)
      throws Exception {
    Map<String, String> values = profileValues(1, index);

    assertThat(values.keySet()).containsExactlyElementsOf(GJR_NAMES);
    assertThat(values.values())
        .containsExactly(drift, longRunVolatility, alpha, beta, gamma, degreesOfFreedom);
  }

  @Test
  void brownian_and_gjr_garch_profiles_share_drift_and_volatility() throws Exception {
    String body = body();
    List<String> ids = JsonPath.read(body, "$[0].profiles[*].id");

    for (int i = 0; i < ids.size(); i++) {
      Map<String, String> gbm = valuesByName(JsonPath.read(body, "$[0].profiles[" + i + "]"));
      Map<String, String> gjr = valuesByName(JsonPath.read(body, "$[1].profiles[" + i + "]"));

      assertThat(JsonPath.<String>read(body, "$[1].profiles[" + i + "].id")).isEqualTo(ids.get(i));
      assertThat(gbm.get("annualDrift")).as(ids.get(i)).isEqualTo(gjr.get("annualDrift"));
      assertThat(gbm.get("annualVolatility"))
          .as(ids.get(i))
          .isEqualTo(gjr.get("longRunVolatility"));
    }
  }

  @ParameterizedTest(name = "model {0}")
  @CsvSource({"0", "1"})
  void the_default_profile_values_are_the_parameter_defaults(int model) throws Exception {
    String body = body();
    String defaultId = JsonPath.read(body, "$[" + model + "].defaultProfileId");
    List<Map<String, Object>> profiles = JsonPath.read(body, "$[" + model + "].profiles");
    Map<String, Object> defaultProfile =
        profiles.stream().filter(p -> defaultId.equals(p.get("id"))).findFirst().orElseThrow();
    List<Map<String, Object>> parameters = JsonPath.read(body, "$[" + model + "].parameters");
    Map<String, String> defaults = new LinkedHashMap<>();
    parameters.forEach(p -> defaults.put((String) p.get("name"), (String) p.get("defaultValue")));

    assertThat(valuesByName(defaultProfile)).isEqualTo(defaults);
  }

  @Test
  void lists_every_registered_profile_in_order() throws Exception {
    List<String> registered = assetProfiles.all().stream().map(AssetProfile::id).toList();
    String body = body();

    for (int model = 0; model < 2; model++) {
      List<String> listed = JsonPath.read(body, "$[" + model + "].profiles[*].id");
      assertThat(listed).isNotEmpty().containsExactlyElementsOf(registered);
    }
  }

  @Test
  void publishes_models_profiles_and_values_with_exactly_the_contract_keys() throws Exception {
    String body = body();
    Map<String, Object> model = JsonPath.read(body, "$[0]");
    Map<String, Object> profile = JsonPath.read(body, "$[0].profiles[0]");
    Map<String, Object> value = JsonPath.read(body, "$[0].profiles[0].values[0]");

    assertThat(model).containsOnlyKeys("id", "name", "parameters", "defaultProfileId", "profiles");
    assertThat(profile).containsOnlyKeys("id", "name", "values");
    assertThat(value).containsOnlyKeys("name", "label", "type", "value");
    assertThat(value.get("value")).isInstanceOf(String.class);
  }

  @Test
  void lists_every_registered_model_in_order() throws Exception {
    List<String> registeredIds = models.descriptors().stream().map(StrategyDescriptor::id).toList();

    List<String> listedIds = JsonPath.read(body(), "$[*].id");

    assertThat(listedIds).isNotEmpty().containsExactlyElementsOf(registeredIds);
  }
}
