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
import com.simulator.support.FakeMarketDataSource;
import com.simulator.support.TestMarketData;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// El repositorio en memoria se comparte dentro del contexto: cada test usa su propio ticker.
@SpringBootTest
@AutoConfigureMockMvc
@Import(TickerImportControllerTest.OfflineMarketData.class)
class TickerImportControllerTest {

  private static final String IMPORTS = "/api/v1/ticker-imports";
  private static final String SIMULATIONS = "/api/v1/simulations";
  private static final String INVALID_IMPORT = "Importación no válida";
  private static final String NO_SESSIONS = "No hay sesiones con datos en ese periodo.";

  private static final String BACKTEST_REQUEST =
      """
      {"strategyId":"ma-crossover",\
      "parameters":{"maType":"SMA","shortWindow":"2","longWindow":"3"},\
      "initialCapital":10000,"commissionPercent":0}
      """;

  // Nombres de método distintos a los de MarketDataWiring: Spring Boot no permite sobrescribir
  // beans por nombre, y @Primary hace que el adaptador real exista pero nunca se use.
  @TestConfiguration
  static class OfflineMarketData {

    @Bean
    @Primary
    FakeMarketDataSource fakeMarketDataSource() {
      return new FakeMarketDataSource();
    }

    @Bean
    @Primary
    Clock fixedTestClock() {
      return TestMarketData.CLOCK;
    }
  }

  @Autowired private MockMvc mockMvc;
  @Autowired private FakeMarketDataSource fake;

  private ResultActions importTicker(String ticker, LocalDate from, LocalDate to) throws Exception {
    String request =
        """
        {"ticker":"%s","from":"%s","to":"%s"}
        """
            .formatted(ticker, from, to);
    return importRaw(request);
  }

  private ResultActions importTicker(String ticker) throws Exception {
    return importTicker(ticker, TestMarketData.FROM, TestMarketData.TO);
  }

  private ResultActions importRaw(String request) throws Exception {
    return mockMvc.perform(post(IMPORTS).contentType(APPLICATION_JSON).content(request));
  }

  private String createdId(ResultActions result) throws Exception {
    return JsonPath.read(bodyOf(result.andExpect(status().isCreated())), "$.id");
  }

  private String generate(String ticker) throws Exception {
    String request =
        """
        {"ticker":"%s","startDate":"2026-01-02","days":5,"paths":1,"seed":7,\
        "initialPrice":100.0,"annualDrift":0.08,"annualVolatility":0.25}
        """
            .formatted(ticker);
    return createdId(
        mockMvc.perform(post(SIMULATIONS).contentType(APPLICATION_JSON).content(request)));
  }

  private String listBody() throws Exception {
    return bodyOf(mockMvc.perform(get(SIMULATIONS)).andExpect(status().isOk()));
  }

  private int listSize() throws Exception {
    List<Object> items = JsonPath.read(listBody(), "$");
    return items.size();
  }

  private static String bodyOf(ResultActions result) throws Exception {
    return result.andReturn().getResponse().getContentAsString();
  }

  @Test
  void imports_a_ticker_and_returns_it_as_a_stored_asset() throws Exception {
    importTicker("aapl")
        .andExpect(status().isCreated())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
        .andExpect(jsonPath("$.ticker").value("AAPL"))
        .andExpect(jsonPath("$.source").value("TWELVE_DATA"))
        .andExpect(jsonPath("$.pathCount").value(1))
        .andExpect(jsonPath("$.days").value(4))
        .andExpect(jsonPath("$.startDate").value("2025-01-02"))
        .andExpect(jsonPath("$.seed").value(0))
        .andExpect(jsonPath("$.annualDrift").value(0.0))
        .andExpect(jsonPath("$.annualVolatility").value(0.0))
        .andExpect(jsonPath("$.paths[0].candles[0].date").value("2025-01-02"))
        .andExpect(jsonPath("$.paths[0].candles[0].open").value(100.0))
        .andExpect(jsonPath("$.paths[0].candles[0].high").value(110.0))
        .andExpect(jsonPath("$.paths[0].candles[0].low").value(95.0))
        .andExpect(jsonPath("$.paths[0].candles[0].close").value(105.0))
        .andExpect(jsonPath("$.paths[0].candles[0].volume").value(1000))
        .andExpect(jsonPath("$.paths[0].candles[2].high").value(106.0))
        .andExpect(jsonPath("$.market.symbol").value("AAPL"))
        .andExpect(jsonPath("$.market.name").value(TestMarketData.NAME))
        .andExpect(jsonPath("$.market.currency").value(TestMarketData.CURRENCY))
        .andExpect(
            jsonPath("$.market.annualizedReturn")
                .value(
                    Matchers.closeTo(
                        TestMarketData.AAPL_ANNUALIZED_RETURN, TestMarketData.RETURN_TOLERANCE)))
        .andExpect(
            jsonPath("$.market.annualizedVolatility")
                .value(
                    Matchers.closeTo(
                        TestMarketData.AAPL_ANNUALIZED_VOLATILITY,
                        TestMarketData.VOLATILITY_TOLERANCE)));
  }

  @Test
  void stored_real_ticker_is_listed_and_fetched_with_its_source() throws Exception {
    String realId = createdId(importTicker("LIST"));
    String generatedId = generate("SIML");

    String list = listBody();
    List<String> realSource = JsonPath.read(list, "$[?(@.id == '%s')].source".formatted(realId));
    List<String> generatedSource =
        JsonPath.read(list, "$[?(@.id == '%s')].source".formatted(generatedId));
    assertThat(realSource).containsExactly("TWELVE_DATA");
    assertThat(generatedSource).containsExactly("SIMULATED");

    mockMvc
        .perform(get(SIMULATIONS + "/{id}", realId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.source").value("TWELVE_DATA"))
        .andExpect(jsonPath("$.market.symbol").value("LIST"))
        .andExpect(jsonPath("$.market.name").value(TestMarketData.NAME));
    mockMvc
        .perform(get(SIMULATIONS + "/{id}", generatedId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.source").value("SIMULATED"))
        .andExpect(jsonPath("$.market").value(Matchers.nullValue()));
  }

  @Test
  void backtest_on_a_real_ticker_repeats_identically_without_fetching_again() throws Exception {
    String id = createdId(importTicker("BTST"));

    String first = bodyOf(backtest(id).andExpect(status().isOk()));
    String second = bodyOf(backtest(id).andExpect(status().isOk()));

    assertThat(second).isEqualTo(first);
    assertThat(fake.calls("BTST")).isEqualTo(1);
  }

  private ResultActions backtest(String id) throws Exception {
    return mockMvc.perform(
        post(SIMULATIONS + "/{id}/paths/0/backtests", id)
            .contentType(APPLICATION_JSON)
            .content(BACKTEST_REQUEST));
  }

  @Test
  void reimport_replaces_the_previous_copy_and_respects_generated_names() throws Exception {
    String firstId = createdId(importTicker("RPL"));
    String secondBody =
        bodyOf(
            importTicker("RPL", LocalDate.of(2025, 1, 2), LocalDate.of(2025, 1, 3))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.days").value(2)));

    assertThat((String) JsonPath.read(secondBody, "$.id")).isEqualTo(firstId);
    List<Object> copies = JsonPath.read(listBody(), "$[?(@.ticker == 'RPL')]");
    assertThat(copies).hasSize(1);

    generate("GEN");
    String importedGen =
        bodyOf(importTicker("GEN").andExpect(jsonPath("$.ticker").value("GEN-001")));
    String reimportedGen =
        bodyOf(importTicker("GEN").andExpect(jsonPath("$.ticker").value("GEN-001")));

    assertThat((String) JsonPath.read(reimportedGen, "$.id"))
        .isEqualTo(JsonPath.read(importedGen, "$.id"));
  }

  @Test
  void imported_ticker_reports_twelve_data_as_source() throws Exception {
    String id =
        createdId(importTicker("TDAT").andExpect(jsonPath("$.source").value("TWELVE_DATA")));

    List<String> listedSource =
        JsonPath.read(listBody(), "$[?(@.id == '%s')].source".formatted(id));
    assertThat(listedSource).containsExactly("TWELVE_DATA");
  }

  @Test
  void unknown_ticker_is_a_field_error() throws Exception {
    int before = listSize();

    importTicker("zzzz")
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Ticker desconocido"))
        .andExpect(jsonPath("$.detail").value("No existe el ticker «ZZZZ» en Twelve Data"))
        .andExpect(jsonPath("$.parameter").value("ticker"));

    assertThat(listSize()).isEqualTo(before);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      nullValues = "-",
      value = {
        "NOKEY | 503 | Twelve Data sin configurar | "
            + "Falta configurar la clave de Twelve Data (TWELVEDATA_API_KEY). | -",
        "BUSY | 429 | Twelve Data limita las peticiones | "
            + "Twelve Data está limitando las peticiones. "
            + "Espera un minuto y vuelve a intentarlo. | -",
        "NOPLAN | 400 | Ticker fuera del plan | "
            + "Tu plan de Twelve Data no incluye el ticker «NOPLAN». | ticker",
        "ZZZZ | 400 | Ticker desconocido | No existe el ticker «ZZZZ» en Twelve Data | ticker",
        "DOWN | 502 | Twelve Data no disponible | "
            + "No se pudo conectar con Twelve Data. Inténtalo de nuevo. | -"
      })
  void source_errors_are_reported_without_storing(
      String ticker, int httpStatus, String title, String detail, String parameter)
      throws Exception {
    importTicker(ticker)
        .andExpect(status().is(httpStatus))
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(title))
        .andExpect(jsonPath("$.detail").value(detail))
        .andExpect(
            parameter == null
                ? jsonPath("$.parameter").doesNotExist()
                : jsonPath("$.parameter").value(parameter));

    List<Object> stored = JsonPath.read(listBody(), "$[?(@.ticker == '%s')]".formatted(ticker));
    assertThat(stored).isEmpty();
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "SAME  | 2025-01-08 | 2025-01-08 | to     | La fecha «hasta» debe ser posterior a «desde».",
        "LATE  | 2025-01-02 | 2026-12-08 | to     | La fecha «hasta» no puede ser posterior a hoy.",
        "LONG  | 2006-12-06 | 2026-12-07 | from   | El periodo no puede superar 20 años.",
        "EMPTY | 2025-01-02 | 2025-01-08 | from   | " + NO_SESSIONS,
        "AA PL | 2025-01-02 | 2025-01-08 | ticker | "
            + "El ticker debe tener entre 1 y 20 caracteres: letras, números, punto, guion, ^ o =."
      })
  void invalid_import_is_a_field_error(
      String ticker, LocalDate from, LocalDate to, String parameter, String detail)
      throws Exception {
    int before = listSize();

    importTicker(ticker, from, to)
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(INVALID_IMPORT))
        .andExpect(jsonPath("$.detail").value(detail))
        .andExpect(jsonPath("$.parameter").value(parameter));

    assertThat(listSize()).isEqualTo(before);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "{\"ticker\":\"MISS\",\"to\":\"2025-01-08\"}",
        "{\"ticker\":\"MISS\",\"from\":\"2025-01-02\"}",
        "{\"ticker\":\"  \",\"from\":\"2025-01-02\",\"to\":\"2025-01-08\"}",
        "{\"from\":\"2025-01-02\",\"to\":\"2025-01-08\"}"
      })
  void missing_fields_fail_validation(String request) throws Exception {
    importRaw(request)
        .andExpect(status().isBadRequest())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Validation failed"))
        .andExpect(jsonPath("$.errors").isArray());
  }

  @Test
  void unavailable_source_is_a_bad_gateway() throws Exception {
    importTicker(FakeMarketDataSource.UNAVAILABLE)
        .andExpect(status().isBadGateway())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value("Twelve Data no disponible"))
        .andExpect(
            jsonPath("$.detail").value("No se pudo conectar con Twelve Data. Inténtalo de nuevo."))
        .andExpect(jsonPath("$.parameter").doesNotExist());
  }
}
