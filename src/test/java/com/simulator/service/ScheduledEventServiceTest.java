package com.simulator.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.engine.TradingCalendar;
import com.simulator.domain.event.BaseEventCalendar;
import com.simulator.domain.event.EarningsCalendarParameters;
import com.simulator.domain.event.EventCalendar;
import com.simulator.domain.event.InvalidScheduledEventException;
import com.simulator.domain.event.ScheduledEvent;
import com.simulator.domain.event.ScheduledEventType;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.SimulationConfig;
import com.simulator.domain.model.SimulationResult;
import com.simulator.domain.option.OptionExpiryCalendar;
import com.simulator.persistence.InMemorySimulationRepository;
import com.simulator.service.exceptions.ScheduledEventNotFoundException;
import com.simulator.service.exceptions.SimulationNotFoundException;
import com.simulator.service.properties.SimulationProperties;
import com.simulator.support.FakeEventCalendarRepository;
import com.simulator.support.TestMarketData;
import com.simulator.support.TestSimulations;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class ScheduledEventServiceTest {

  private static final int DAYS = 300;
  private static final LocalDate APRIL_10 = LocalDate.of(2026, 4, 10);
  private static final LocalDate FEBRUARY_3 = LocalDate.of(2026, 2, 3);
  private static final UUID UNKNOWN = UUID.fromString("00000000-0000-0000-0000-000000000099");
  private static final double DEFAULT_MOVE = 0.05;

  private final BaseEventCalendar base =
      new BaseEventCalendar(
          EarningsCalendarParameters.standard(),
          TradingCalendar.weekdays(),
          new OptionExpiryCalendar(TradingCalendar.weekdays()));
  private final FakeEventCalendarRepository events = new FakeEventCalendarRepository();
  private final SimulationService simulations = simulations();
  private final ScheduledEventService service = service(simulations, events);

  private static SimulationService simulations() {
    return new SimulationService(
        TestSimulations.engine(),
        new InMemorySimulationRepository(),
        TestMarketData.sequentialIds(),
        new SimulationProperties(100, 5040));
  }

  private ScheduledEventService service(
      SimulationService simulations, FakeEventCalendarRepository repository) {
    return new ScheduledEventService(simulations, repository, base, TestMarketData.sequentialIds());
  }

  private static SimulationConfig config(String profileId) {
    return TestSimulations.config(
        1, DAYS, TestSimulations.gbm(0.08, 0.25).withAssetProfile(profileId));
  }

  private SimulationResult stock() {
    return simulations.simulate(config("large-cap"));
  }

  private SimulationResult imported() {
    return simulations.storeImported(TestMarketData.imported(TestMarketData.id(500), "AAPL"));
  }

  private static ScheduledEvent event(
      long sequence, LocalDate date, ScheduledEventType type, double move) {
    return new ScheduledEvent(TestMarketData.id(sequence), date, type, move);
  }

  private static Stream<Named<Consumer<ScheduledEventService>>> operationsOnAnUnknownAsset() {
    return Stream.of(
        Named.of("calendar", s -> s.calendar(UNKNOWN)),
        Named.of("add", s -> s.add(UNKNOWN, APRIL_10, ScheduledEventType.NEWS, 0.02)),
        Named.of(
            "update", s -> s.update(UNKNOWN, UNKNOWN, APRIL_10, ScheduledEventType.NEWS, 0.02)),
        Named.of("delete", s -> s.delete(UNKNOWN, UNKNOWN)));
  }

  @Test
  void simulated_stock_without_edits_returns_its_base_calendar() {
    var stock = stock();

    var calendar = service.calendar(stock.id());

    assertThat(calendar).isEqualTo(base.of(stock));
    assertThat(calendar.events()).isNotEmpty();
    assertThat(events.replaces()).isEmpty();
  }

  @Test
  void simulated_index_has_an_empty_calendar() {
    var index = simulations.simulate(config("global-index"));

    assertThat(service.calendar(index.id()).events()).isEmpty();
  }

  @Test
  void imported_ticker_starts_empty() {
    assertThat(service.calendar(imported().id()).events()).isEmpty();
  }

  @ParameterizedTest
  @MethodSource("operationsOnAnUnknownAsset")
  void unknown_asset_throws(Consumer<ScheduledEventService> operation) {
    assertThatThrownBy(() -> operation.accept(service))
        .isInstanceOf(SimulationNotFoundException.class);
    assertThat(events.replaces()).isEmpty();
  }

  @Test
  void add_to_an_imported_ticker() {
    var asset = imported();

    var added = service.add(asset.id(), APRIL_10, ScheduledEventType.EARNINGS, 0.07);

    var expected = event(1, APRIL_10, ScheduledEventType.EARNINGS, 0.07);
    assertThat(added).isEqualTo(expected);
    assertThat(events.replaces())
        .containsExactly(
            new FakeEventCalendarRepository.Replace(asset.id(), asset.origin(), List.of(expected)));
    assertThat(service.calendar(asset.id()).events()).containsExactly(expected);
  }

  @Test
  void add_without_move_uses_the_default() {
    var asset = imported();

    var added = service.add(asset.id(), APRIL_10, ScheduledEventType.MACRO, null);

    assertThat(added.expectedMove()).isEqualTo(DEFAULT_MOVE);
    assertThat(added.expectedMove()).isEqualTo(base.parameters().expectedMove());
    assertThat(service.defaultExpectedMove()).isEqualTo(DEFAULT_MOVE);
  }

  @Test
  void add_to_a_simulated_stock_keeps_its_base_events() {
    var stock = stock();
    var baseEvents = base.of(stock).events();

    var added = service.add(stock.id(), FEBRUARY_3, ScheduledEventType.NEWS, 0.03);

    var all = new ArrayList<>(baseEvents);
    all.add(added);
    assertThat(service.calendar(stock.id())).isEqualTo(new EventCalendar(all));
    assertThat(service.calendar(stock.id()).events()).hasSize(baseEvents.size() + 1);
    assertThat(events.lastReplace().origin()).isEqualTo(AssetOrigin.SIMULATED);
    assertThat(events.lastReplace().events()).hasSize(baseEvents.size() + 1);
  }

  @Test
  void add_with_same_date_and_type_is_rejected() {
    var stock = stock();
    var first = base.of(stock).events().getFirst();

    assertThatThrownBy(() -> service.add(stock.id(), first.date(), first.type(), 0.02))
        .isInstanceOfSatisfying(
            InvalidScheduledEventException.class, e -> assertThat(e.field()).isEqualTo("date"));
    assertThat(events.replaces()).isEmpty();
  }

  @Test
  void add_with_same_date_and_another_type_is_accepted() {
    var stock = stock();
    var first = base.of(stock).events().getFirst();

    var added = service.add(stock.id(), first.date(), ScheduledEventType.NEWS, 0.02);

    assertThat(service.calendar(stock.id()).find(added.id())).contains(added);
    assertThat(service.calendar(stock.id()).find(first.id())).contains(first);
  }

  @ParameterizedTest
  @ValueSource(doubles = {0.0, -0.01, 1.01, Double.NaN})
  void invalid_move_is_rejected(double move) {
    var asset = imported();

    assertThatThrownBy(() -> service.add(asset.id(), APRIL_10, ScheduledEventType.NEWS, move))
        .isInstanceOfSatisfying(
            InvalidScheduledEventException.class,
            e -> assertThat(e.field()).isEqualTo("expectedMove"));
    assertThat(events.replaces()).isEmpty();
  }

  @Test
  void a_move_of_one_is_accepted() {
    var asset = imported();

    assertThat(service.add(asset.id(), APRIL_10, ScheduledEventType.NEWS, 1.0).expectedMove())
        .isEqualTo(1.0);
  }

  @Test
  void update_keeps_the_id() {
    var stock = stock();
    var baseEvent = base.of(stock).events().getFirst();
    var manual = service.add(stock.id(), FEBRUARY_3, ScheduledEventType.NEWS, 0.03);
    var moved = baseEvent.date().plusDays(1);

    var updatedBase =
        service.update(stock.id(), baseEvent.id(), moved, ScheduledEventType.EARNINGS, 0.10);
    var updatedManual =
        service.update(stock.id(), manual.id(), FEBRUARY_3, ScheduledEventType.MACRO, 0.03);

    assertThat(updatedBase)
        .isEqualTo(new ScheduledEvent(baseEvent.id(), moved, ScheduledEventType.EARNINGS, 0.10));
    assertThat(updatedManual)
        .isEqualTo(new ScheduledEvent(manual.id(), FEBRUARY_3, ScheduledEventType.MACRO, 0.03));
    var calendar = service.calendar(stock.id());
    assertThat(calendar.find(baseEvent.id())).contains(updatedBase);
    assertThat(calendar.find(manual.id())).contains(updatedManual);
    assertThat(calendar.events()).hasSize(base.of(stock).events().size() + 1);
  }

  @Test
  void update_of_a_simulated_stock_stores_the_whole_calendar() {
    var stock = stock();
    var baseEvents = base.of(stock).events();

    service.update(
        stock.id(), baseEvents.getFirst().id(), APRIL_10, ScheduledEventType.CORPORATE, 0.2);

    assertThat(events.replaces()).hasSize(1);
    assertThat(events.lastReplace().events()).hasSize(baseEvents.size());
    assertThat(events.lastReplace().origin()).isEqualTo(AssetOrigin.SIMULATED);
  }

  @Test
  void update_without_move_uses_the_default() {
    var asset = imported();
    var added = service.add(asset.id(), APRIL_10, ScheduledEventType.NEWS, 0.5);

    var updated = service.update(asset.id(), added.id(), APRIL_10, ScheduledEventType.NEWS, null);

    assertThat(updated.expectedMove()).isEqualTo(DEFAULT_MOVE);
  }

  @Test
  void update_onto_an_occupied_slot_is_rejected() {
    var asset = imported();
    service.add(asset.id(), APRIL_10, ScheduledEventType.NEWS, 0.02);
    var other = service.add(asset.id(), FEBRUARY_3, ScheduledEventType.NEWS, 0.02);

    assertThatThrownBy(
            () -> service.update(asset.id(), other.id(), APRIL_10, ScheduledEventType.NEWS, 0.02))
        .isInstanceOfSatisfying(
            InvalidScheduledEventException.class, e -> assertThat(e.field()).isEqualTo("date"));
    assertThat(events.replaces()).hasSize(2);
  }

  @Test
  void update_with_invalid_move_is_rejected() {
    var asset = imported();
    var added = service.add(asset.id(), APRIL_10, ScheduledEventType.NEWS, 0.02);

    assertThatThrownBy(
            () -> service.update(asset.id(), added.id(), APRIL_10, ScheduledEventType.NEWS, 0.0))
        .isInstanceOfSatisfying(
            InvalidScheduledEventException.class,
            e -> assertThat(e.field()).isEqualTo("expectedMove"));
    assertThat(service.calendar(asset.id()).events()).containsExactly(added);
  }

  @Test
  void update_of_an_unknown_event_throws() {
    var stock = stock();

    assertThatThrownBy(
            () -> service.update(stock.id(), UNKNOWN, APRIL_10, ScheduledEventType.NEWS, 0.02))
        .isInstanceOf(ScheduledEventNotFoundException.class)
        .hasMessage("No existe el evento " + UNKNOWN + " en este activo.");
    assertThat(events.replaces()).isEmpty();
  }

  @Test
  void delete_removes_the_event() {
    var stock = stock();
    var baseEvents = base.of(stock).events();
    var removed = baseEvents.getFirst();

    service.delete(stock.id(), removed.id());

    var calendar = service.calendar(stock.id());
    assertThat(calendar.find(removed.id())).isEmpty();
    assertThat(calendar.events())
        .containsExactlyElementsOf(baseEvents.subList(1, baseEvents.size()));
    assertThat(service.calendar(stock.id())).isEqualTo(calendar);
  }

  @Test
  void deleting_every_event_leaves_an_empty_calendar_not_the_base() {
    var stock = stock();
    base.of(stock).events().forEach(event -> service.delete(stock.id(), event.id()));

    assertThat(service.calendar(stock.id()).events()).isEmpty();
    assertThat(events.findByAsset(stock.id())).contains(List.of());
    assertThat(events.lastReplace().events()).isEmpty();
  }

  @Test
  void deleting_the_only_manual_event_of_an_imported_ticker_leaves_it_empty() {
    var asset = imported();
    var added = service.add(asset.id(), APRIL_10, ScheduledEventType.NEWS, 0.02);

    service.delete(asset.id(), added.id());

    assertThat(service.calendar(asset.id()).events()).isEmpty();
    assertThat(events.lastReplace().events()).isEmpty();
  }

  @Test
  void delete_of_an_unknown_event_throws() {
    var asset = imported();

    assertThatThrownBy(() -> service.delete(asset.id(), UNKNOWN))
        .isInstanceOf(ScheduledEventNotFoundException.class)
        .hasMessageContaining(UNKNOWN.toString());
    assertThat(events.replaces()).isEmpty();
  }

  @Test
  void calendar_of_a_result_does_not_look_it_up_again() {
    var unstored = TestSimulations.engine().simulate(TestMarketData.id(700), config("large-cap"));

    assertThat(service.calendarOf(unstored)).isEqualTo(base.of(unstored));
  }

  @Test
  void calendar_of_a_result_matches_calendar_by_id() {
    var stock = stock();
    service.add(stock.id(), FEBRUARY_3, ScheduledEventType.NEWS, 0.03);

    assertThat(service.calendarOf(stock)).isEqualTo(service.calendar(stock.id()));
  }

  @Test
  void same_inputs_same_calendar() {
    var otherEvents = new FakeEventCalendarRepository();
    var otherSimulations = simulations();
    var otherService = service(otherSimulations, otherEvents);
    var stock = stock();
    var twin = otherSimulations.simulate(config("large-cap"));

    service.add(stock.id(), FEBRUARY_3, ScheduledEventType.NEWS, 0.03);
    otherService.add(twin.id(), FEBRUARY_3, ScheduledEventType.NEWS, 0.03);

    assertThat(twin.id()).isEqualTo(stock.id());
    assertThat(otherService.calendar(twin.id())).isEqualTo(service.calendar(stock.id()));
  }
}
