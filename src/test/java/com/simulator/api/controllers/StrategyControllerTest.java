package com.simulator.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.simulator.domain.strategy.StrategyDescriptor;
import com.simulator.service.StrategyCatalog;
import java.util.List;
import java.util.Map;
import org.hamcrest.Matchers;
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
class StrategyControllerTest {

  @Autowired private MockMvc mockMvc;

  @Autowired private StrategyCatalog catalog;

  @Test
  void lists_moving_average_crossover() throws Exception {
    mockMvc
        .perform(get("/api/v1/strategies"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$").isArray())
        .andExpect(jsonPath("$[0].id").value("ma-crossover"))
        .andExpect(jsonPath("$[0].name").value("Cruce de medias"))
        .andExpect(jsonPath("$[0].parameters.length()").value(3));
  }

  @Test
  void exposes_parameter_types_defaults_and_ranges() throws Exception {
    mockMvc
        .perform(get("/api/v1/strategies"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].parameters[0].name").value("maType"))
        .andExpect(jsonPath("$[0].parameters[0].label").value("Tipo de media"))
        .andExpect(jsonPath("$[0].parameters[0].type").value("CHOICE"))
        .andExpect(jsonPath("$[0].parameters[0].defaultValue").value("SMA"))
        .andExpect(jsonPath("$[0].parameters[0].min").value(Matchers.nullValue()))
        .andExpect(jsonPath("$[0].parameters[0].max").value(Matchers.nullValue()))
        .andExpect(jsonPath("$[0].parameters[0].options").value(Matchers.contains("SMA", "EMA")))
        .andExpect(jsonPath("$[0].parameters[1].name").value("shortWindow"))
        .andExpect(jsonPath("$[0].parameters[1].label").value("Ventana corta"))
        .andExpect(jsonPath("$[0].parameters[1].type").value("INTEGER"))
        .andExpect(jsonPath("$[0].parameters[1].defaultValue").value("7"))
        .andExpect(jsonPath("$[0].parameters[1].min").value(2))
        .andExpect(jsonPath("$[0].parameters[1].max").value(200))
        .andExpect(jsonPath("$[0].parameters[1].options").isEmpty())
        .andExpect(jsonPath("$[0].parameters[2].name").value("longWindow"))
        .andExpect(jsonPath("$[0].parameters[2].label").value("Ventana larga"))
        .andExpect(jsonPath("$[0].parameters[2].type").value("INTEGER"))
        .andExpect(jsonPath("$[0].parameters[2].defaultValue").value("21"))
        .andExpect(jsonPath("$[0].parameters[2].min").value(3))
        .andExpect(jsonPath("$[0].parameters[2].max").value(400))
        .andExpect(jsonPath("$[0].parameters[2].options").isEmpty());
  }

  @Test
  void serializes_null_range_explicitly_for_choice_parameters() throws Exception {
    // El front distingue «sin rango» por la presencia de la clave con null (contrato del plan).
    String body =
        mockMvc
            .perform(get("/api/v1/strategies"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

    Map<String, Object> choice = JsonPath.read(body, "$[0].parameters[0]");
    assertThat(choice)
        .containsOnlyKeys("name", "label", "type", "defaultValue", "min", "max", "options")
        .containsEntry("min", null)
        .containsEntry("max", null);
  }

  @Test
  void publishes_integer_range_as_decimal_numbers() throws Exception {
    String body =
        mockMvc
            .perform(get("/api/v1/strategies"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

    Object min = JsonPath.read(body, "$[0].parameters[1].min");
    Object max = JsonPath.read(body, "$[0].parameters[1].max");
    assertThat(min).isEqualTo(2.0);
    assertThat(max).isEqualTo(200.0);
  }

  @Test
  void lists_every_strategy_registered_in_the_catalog_in_order() throws Exception {
    List<String> registeredIds =
        catalog.descriptors().stream().map(StrategyDescriptor::id).toList();

    String body =
        mockMvc
            .perform(get("/api/v1/strategies"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

    List<String> listedIds = JsonPath.read(body, "$[*].id");
    assertThat(listedIds).isNotEmpty().containsExactlyElementsOf(registeredIds);
  }

  @Test
  void lists_donchian_breakout_after_moving_average_crossover() throws Exception {
    mockMvc
        .perform(get("/api/v1/strategies"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(4))
        .andExpect(jsonPath("$[0].id").value("ma-crossover"))
        .andExpect(jsonPath("$[1].id").value("donchian-breakout"))
        .andExpect(jsonPath("$[1].name").value("Ruptura de canal Donchian"))
        .andExpect(jsonPath("$[1].parameters.length()").value(2));
  }

  @ParameterizedTest(name = "{1}")
  @CsvSource({"0, entryWindow, Entrada, 20", "1, exitWindow, Salida, 10"})
  void exposes_donchian_window_parameters(int index, String name, String label, String defaultValue)
      throws Exception {
    String parameter = "$[1].parameters[" + index + "]";
    mockMvc
        .perform(get("/api/v1/strategies"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(parameter + ".name").value(name))
        .andExpect(jsonPath(parameter + ".label").value(label))
        .andExpect(jsonPath(parameter + ".type").value("INTEGER"))
        .andExpect(jsonPath(parameter + ".defaultValue").value(defaultValue))
        .andExpect(jsonPath(parameter + ".min").value(2))
        .andExpect(jsonPath(parameter + ".max").value(250))
        .andExpect(jsonPath(parameter + ".options").isEmpty());
  }

  @Test
  void lists_buy_the_dip_after_donchian_breakout() throws Exception {
    mockMvc
        .perform(get("/api/v1/strategies"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[1].id").value("donchian-breakout"))
        .andExpect(jsonPath("$[2].id").value("buy-the-dip"))
        .andExpect(jsonPath("$[2].name").value("Compra tras caídas"))
        .andExpect(jsonPath("$[2].parameters.length()").value(2));
  }

  @ParameterizedTest(name = "{1}")
  @CsvSource(
      delimiter = '|',
      value = {
        "0 | drawdown   | Caída desde máximos           | PERCENT | 0.1 | 0.01 | 0.9",
        "1 | peakWindow | Ventana de máximos (sesiones) | INTEGER | 252 | 20   | 1260"
      })
  void exposes_buy_the_dip_parameters(
      int index,
      String name,
      String label,
      String type,
      String defaultValue,
      double min,
      double max)
      throws Exception {
    String parameter = "$[2].parameters[" + index + "]";
    mockMvc
        .perform(get("/api/v1/strategies"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(parameter + ".name").value(name))
        .andExpect(jsonPath(parameter + ".label").value(label))
        .andExpect(jsonPath(parameter + ".type").value(type))
        .andExpect(jsonPath(parameter + ".defaultValue").value(defaultValue))
        .andExpect(jsonPath(parameter + ".min").value(min))
        .andExpect(jsonPath(parameter + ".max").value(max))
        .andExpect(jsonPath(parameter + ".options").isEmpty());
  }

  @Test
  void lists_weekday_after_buy_the_dip() throws Exception {
    mockMvc
        .perform(get("/api/v1/strategies"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[2].id").value("buy-the-dip"))
        .andExpect(jsonPath("$[3].id").value("weekday"))
        .andExpect(jsonPath("$[3].name").value("Día de la semana"))
        .andExpect(jsonPath("$[3].parameters.length()").value(2));
  }

  @ParameterizedTest(name = "{1}")
  @CsvSource({"0, buyDay, Día de compra, Lunes", "1, sellDay, Día de venta, Viernes"})
  void exposes_weekday_parameters(int index, String name, String label, String defaultValue)
      throws Exception {
    String parameter = "$[3].parameters[" + index + "]";
    mockMvc
        .perform(get("/api/v1/strategies"))
        .andExpect(status().isOk())
        .andExpect(jsonPath(parameter + ".name").value(name))
        .andExpect(jsonPath(parameter + ".label").value(label))
        .andExpect(jsonPath(parameter + ".type").value("CHOICE"))
        .andExpect(jsonPath(parameter + ".defaultValue").value(defaultValue))
        .andExpect(jsonPath(parameter + ".min").value(Matchers.nullValue()))
        .andExpect(jsonPath(parameter + ".max").value(Matchers.nullValue()))
        .andExpect(
            jsonPath(parameter + ".options")
                .value(Matchers.contains("Lunes", "Martes", "Miércoles", "Jueves", "Viernes")));
  }
}
