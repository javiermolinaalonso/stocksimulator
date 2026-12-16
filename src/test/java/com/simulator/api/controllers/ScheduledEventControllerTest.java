package com.simulator.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationResult;
import com.simulator.service.SimulationService;
import com.simulator.support.OfflineMarketData;
import com.simulator.support.TestMarketData;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.List;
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

// OfflineMarketData para no tocar la red; el ticker real largo se guarda con el servicio.
@SpringBootTest
@AutoConfigureMockMvc
@Import(OfflineMarketData.class)
class ScheduledEventControllerTest {

  private static final String SIMULATIONS = "/api/v1/simulations";
  private static final String EVENTS = "/api/v1/simulations/{id}/events";
  private static final String EVENT = "/api/v1/simulations/{id}/events/{eventId}";
  private static final String CHAIN = "/api/v1/simulations/{id}/paths/{pathIndex}/option-chain";
  private static final String UNKNOWN_ID = "00000000-0000-0000-0000-000000000099";
  private static final String DATE = "2026-12-24";
  private static final int SESSION_INDEX = 260;

  @Autowired private MockMvc mockMvc;
  @Autowired private SimulationService simulations;

  private String simulationId;
  private String simulationBody;

  @BeforeEach
  void createSimulation() throws Exception {
    String request =
        """
        {"ticker":"EVENTS","startDate":"2026-01-02","days":300,"paths":2,"seed":42,\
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
    simulationBody =
        bodyOf(
            mockMvc.perform(get(SIMULATIONS + "/{id}", simulationId)).andExpect(status().isOk()));
  }

  private static String bodyOf(ResultActions result) throws Exception {
    return result.andReturn().getResponse().getContentAsString();
  }

  private static String json(String date, String type, String expectedMove) {
    String move = expectedMove == null ? "" : ",\"expectedMove\":" + expectedMove;
    return "{\"date\":\"%s\",\"type\":\"%s\"%s}".formatted(date, type, move);
  }

  private ResultActions list(String id) throws Exception {
    return mockMvc.perform(get(EVENTS, id));
  }

  private ResultActions create(String id, String body) throws Exception {
    return mockMvc.perform(post(EVENTS, id).contentType(APPLICATION_JSON).content(body));
  }

  private ResultActions update(String id, String eventId, String body) throws Exception {
    return mockMvc.perform(put(EVENT, id, eventId).contentType(APPLICATION_JSON).content(body));
  }

  private String created(String id, String body) throws Exception {
    return JsonPath.read(bodyOf(create(id, body).andExpect(status().isCreated())), "$.id");
  }

  private String eventsBody(String id) throws Exception {
    return bodyOf(list(id).andExpect(status().isOk()));
  }

  private static ResultActions assertProblem(ResultActions result, int status, String title)
      throws Exception {
    return result
        .andExpect(status().is(status))
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
        .andExpect(jsonPath("$.title").value(title));
  }

  private String candleDate(int index) {
    return JsonPath.read(simulationBody, "$.paths[1].candles[" + index + "].date");
  }

  @Test
  void lists_the_base_calendar_of_a_simulated_stock() throws Exception {
    String body =
        bodyOf(
            list(simulationId)
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
                .andExpect(jsonPath("$.defaultExpectedMove").value(0.05)));

    List<String> types = JsonPath.read(body, "$.events[*].type");
    List<Number> moves = JsonPath.read(body, "$.events[*].expectedMove");
    List<String> dates = JsonPath.read(body, "$.events[*].date");
    List<String> ids = JsonPath.read(body, "$.events[*].id");
    assertThat(types).isNotEmpty().containsOnly("EARNINGS");
    assertThat(moves).allSatisfy(move -> assertThat(move.doubleValue()).isEqualTo(0.05));
    assertThat(dates).isSorted().doesNotHaveDuplicates();
    assertThat(ids).allSatisfy(id -> assertThat(UUID.fromString(id)).isNotNull());
  }

  @Test
  void a_global_index_has_no_events() throws Exception {
    SimulationResult index =
        simulations.simulate(
            TestSimulations.config(
                1, 300, TestSimulations.gbm(0.08, 0.25).withAssetProfile("global-index")));

    list(index.id().toString())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.defaultExpectedMove").value(0.05))
        .andExpect(jsonPath("$.events").isEmpty());
  }

  @Test
  void lists_events_in_date_order_after_a_create() throws Exception {
    created(simulationId, json("2026-01-05", "NEWS", "0.03"));

    List<String> dates = JsonPath.read(eventsBody(simulationId), "$.events[*].date");

    assertThat(dates).isSorted().contains("2026-01-05");
  }

  @Test
  void unknown_simulation_is_404_on_every_operation() throws Exception {
    String body = json(DATE, "NEWS", null);

    assertProblem(list(UNKNOWN_ID), 404, "Simulation not found");
    assertProblem(create(UNKNOWN_ID, body), 404, "Simulation not found");
    assertProblem(update(UNKNOWN_ID, UNKNOWN_ID, body), 404, "Simulation not found");
    assertProblem(
        mockMvc.perform(delete(EVENT, UNKNOWN_ID, UNKNOWN_ID)), 404, "Simulation not found");
  }

  @Test
  void creates_an_event() throws Exception {
    String body =
        bodyOf(
            create(simulationId, json(DATE, "MACRO", "0.12"))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
                .andExpect(jsonPath("$.date").value(DATE))
                .andExpect(jsonPath("$.type").value("MACRO"))
                .andExpect(jsonPath("$.expectedMove").value(0.12)));
    String id = JsonPath.read(body, "$.id");

    assertThat(UUID.fromString(id)).isNotNull();
    List<String> listed = JsonPath.read(eventsBody(simulationId), "$.events[*].id");
    assertThat(listed).contains(id);
  }

  @Test
  void create_without_expected_move_uses_the_default() throws Exception {
    create(simulationId, json(DATE, "NEWS", null))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.expectedMove").value(0.05));
    create(simulationId, json(DATE, "CORPORATE", "null"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.expectedMove").value(0.05));
  }

  @Test
  void missing_date_or_type_is_400() throws Exception {
    String body =
        bodyOf(
            create(simulationId, "{\"expectedMove\":0.05}")
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Validation failed")));

    List<String> errors = JsonPath.read(body, "$.errors");
    assertThat(errors).anyMatch(error -> error.contains("date"));
    assertThat(errors).anyMatch(error -> error.contains("type"));
    assertProblem(
        update(simulationId, UNKNOWN_ID, "{\"expectedMove\":0.05}"), 400, "Validation failed");
  }

  @Test
  void unknown_type_is_400() throws Exception {
    assertProblem(create(simulationId, json(DATE, "FOO", null)), 400, "Malformed request body");
  }

  @Test
  void malformed_date_or_json_is_400() throws Exception {
    assertProblem(
        create(simulationId, json("not-a-date", "NEWS", null)), 400, "Malformed request body");
    assertProblem(create(simulationId, "{"), 400, "Malformed request body");
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-0.1", "1.5"})
  void move_out_of_range_is_400(String move) throws Exception {
    assertProblem(create(simulationId, json(DATE, "NEWS", move)), 400, "Evento no válido")
        .andExpect(jsonPath("$.parameter").value("expectedMove"));
  }

  @Test
  void same_date_and_type_is_400() throws Exception {
    created(simulationId, json(DATE, "NEWS", "0.04"));

    assertProblem(create(simulationId, json(DATE, "NEWS", "0.06")), 400, "Evento no válido")
        .andExpect(jsonPath("$.parameter").value("date"));
    create(simulationId, json(DATE, "MACRO", "0.06")).andExpect(status().isCreated());
  }

  @Test
  void updates_an_event() throws Exception {
    String id = created(simulationId, json(DATE, "NEWS", "0.04"));

    update(simulationId, id, json("2026-12-28", "CORPORATE", "0.2"))
        .andExpect(status().isOk())
        .andExpect(content().contentTypeCompatibleWith(APPLICATION_JSON))
        .andExpect(jsonPath("$.id").value(id))
        .andExpect(jsonPath("$.date").value("2026-12-28"))
        .andExpect(jsonPath("$.type").value("CORPORATE"))
        .andExpect(jsonPath("$.expectedMove").value(0.2));

    String body = eventsBody(simulationId);
    List<String> ids = JsonPath.read(body, "$.events[*].id");
    assertThat(ids).filteredOn(id::equals).hasSize(1);
    List<String> dates = JsonPath.read(body, "$.events[?(@.id=='" + id + "')].date");
    assertThat(dates).containsExactly("2026-12-28");
  }

  @Test
  void update_without_expected_move_uses_the_default() throws Exception {
    String id = created(simulationId, json(DATE, "NEWS", "0.4"));

    update(simulationId, id, json(DATE, "NEWS", null))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.expectedMove").value(0.05));
  }

  @Test
  void update_with_invalid_move_is_400() throws Exception {
    String id = created(simulationId, json(DATE, "NEWS", "0.04"));

    assertProblem(update(simulationId, id, json(DATE, "NEWS", "2")), 400, "Evento no válido")
        .andExpect(jsonPath("$.parameter").value("expectedMove"));
  }

  @Test
  void updating_an_unknown_event_is_404() throws Exception {
    assertProblem(
        update(simulationId, UNKNOWN_ID, json(DATE, "NEWS", null)), 404, "Evento no encontrado");
  }

  @Test
  void deletes_an_event() throws Exception {
    String id = created(simulationId, json(DATE, "NEWS", "0.04"));

    mockMvc
        .perform(delete(EVENT, simulationId, id))
        .andExpect(status().isNoContent())
        .andExpect(content().string(""));

    List<String> ids = JsonPath.read(eventsBody(simulationId), "$.events[*].id");
    assertThat(ids).doesNotContain(id);
    assertProblem(mockMvc.perform(delete(EVENT, simulationId, id)), 404, "Evento no encontrado");
  }

  @Test
  void deleting_an_unknown_event_is_404() throws Exception {
    assertProblem(
        mockMvc.perform(delete(EVENT, simulationId, UNKNOWN_ID)), 404, "Evento no encontrado");
  }

  @Test
  void the_calendar_of_one_asset_does_not_leak_into_another() throws Exception {
    String other =
        simulations
            .simulate(TestSimulations.config(1, 300, TestSimulations.gbm(0.08, 0.25)))
            .id()
            .toString();
    String before = eventsBody(other);

    created(simulationId, json(DATE, "MACRO", "0.3"));

    assertThat(eventsBody(other)).isEqualTo(before);
  }

  @Test
  void chain_follows_the_calendar() throws Exception {
    List<Candle> candles =
        simulations.findById(UUID.fromString(simulationId)).paths().get(1).candles();
    SimulationResult imported =
        simulations.storeImported(
            TestMarketData.imported(TestMarketData.id(71), "EVENTREAL", candles));
    String realId = imported.id().toString();
    String session = candleDate(SESSION_INDEX);
    String initial = chainBody(realId, session);
    LocalDate firstExpiry = LocalDate.parse(JsonPath.read(initial, "$.expiries[1].expiry"));
    LocalDate secondExpiry = LocalDate.parse(JsonPath.read(initial, "$.expiries[2].expiry"));
    LocalDate eventDate = firstExpiry.plusDays(1);
    assertThat(eventDate).isAfter(session).isBeforeOrEqualTo(secondExpiry);

    String id = created(realId, json(eventDate.toString(), "NEWS", "0.08"));

    String withEvent = chainBody(realId, session);
    assertThat(expiry(withEvent, 1)).isEqualTo(expiry(initial, 1));
    assertThat(expiry(withEvent, 2)).isNotEqualTo(expiry(initial, 2));

    mockMvc.perform(delete(EVENT, realId, id)).andExpect(status().isNoContent());

    assertThat(chainBody(realId, session)).isEqualTo(initial);
  }

  private String chainBody(String id, String session) throws Exception {
    return bodyOf(
        mockMvc.perform(get(CHAIN, id, 0).param("session", session)).andExpect(status().isOk()));
  }

  private static Object expiry(String body, int index) {
    return JsonPath.read(body, "$.expiries[" + index + "]");
  }
}
