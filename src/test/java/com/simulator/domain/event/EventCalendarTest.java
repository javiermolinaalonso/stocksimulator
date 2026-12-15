package com.simulator.domain.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.option.ScheduledEventMove;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EventCalendarTest {

  private static final LocalDate APRIL_10 = LocalDate.of(2026, 4, 10);
  private static final LocalDate JAN_5 = LocalDate.of(2026, 1, 5);
  private static final UUID ID1 = new UUID(0, 1);
  private static final UUID ID2 = new UUID(0, 2);
  private static final UUID ID3 = new UUID(0, 3);
  private static final UUID ID4 = new UUID(0, 4);

  private static ScheduledEvent event(
      UUID id, LocalDate date, ScheduledEventType type, double move) {
    return new ScheduledEvent(id, date, type, move);
  }

  private static ScheduledEvent event(UUID id, LocalDate date, ScheduledEventType type) {
    return event(id, date, type, 0.05);
  }

  private static void assertDateConflict(Throwable thrown) {
    assertThat(thrown)
        .isInstanceOfSatisfying(
            InvalidScheduledEventException.class, e -> assertThat(e.field()).isEqualTo("date"));
  }

  @Test
  void sorts_by_date_then_type_then_id() {
    var e3 = event(ID3, APRIL_10, ScheduledEventType.MACRO);
    var e2 = event(ID2, APRIL_10, ScheduledEventType.EARNINGS);
    var e1 = event(ID1, JAN_5, ScheduledEventType.NEWS);

    var calendar = new EventCalendar(List.of(e3, e2, e1));

    assertThat(calendar.events()).containsExactly(e1, e2, e3);
  }

  @Test
  void events_are_an_immutable_copy() {
    var e1 = event(ID1, JAN_5, ScheduledEventType.NEWS);
    var source = new ArrayList<>(List.of(e1));
    var calendar = new EventCalendar(source);

    source.add(event(ID2, APRIL_10, ScheduledEventType.MACRO));

    assertThat(calendar.events()).containsExactly(e1);
    assertThatThrownBy(() -> calendar.events().add(event(ID3, APRIL_10, ScheduledEventType.NEWS)))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void empty_calendar_has_no_events_nor_moves() {
    var calendar = EventCalendar.empty();

    assertThat(calendar.events()).isEmpty();
    assertThat(calendar.moves()).isEmpty();
  }

  @Test
  void rejects_null_event_list() {
    assertThatThrownBy(() -> new EventCalendar(null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  void rejects_duplicated_ids() {
    var first = event(ID1, JAN_5, ScheduledEventType.NEWS);
    var second = event(ID1, APRIL_10, ScheduledEventType.MACRO);

    assertThatThrownBy(() -> new EventCalendar(List.of(first, second)))
        .isInstanceOf(IllegalArgumentException.class)
        .isNotInstanceOf(InvalidScheduledEventException.class);
  }

  @Test
  void rejects_same_date_and_type() {
    var first = event(ID1, APRIL_10, ScheduledEventType.EARNINGS);
    var second = event(ID2, APRIL_10, ScheduledEventType.EARNINGS);

    assertThatThrownBy(() -> new EventCalendar(List.of(first, second)))
        .satisfies(EventCalendarTest::assertDateConflict)
        .hasMessage("Ya hay un evento de resultados el 2026-04-10.");
  }

  @Test
  void allows_same_date_with_different_types() {
    var earnings = event(ID1, APRIL_10, ScheduledEventType.EARNINGS);
    var macro = event(ID2, APRIL_10, ScheduledEventType.MACRO);

    assertThat(new EventCalendar(List.of(macro, earnings)).events())
        .containsExactly(earnings, macro);
  }

  @Test
  void with_adds_keeping_order_and_returns_a_new_calendar() {
    var e1 = event(ID1, JAN_5, ScheduledEventType.NEWS);
    var e3 = event(ID3, APRIL_10, ScheduledEventType.MACRO);
    var original = new EventCalendar(List.of(e1, e3));
    var added = event(ID2, APRIL_10, ScheduledEventType.EARNINGS);

    var updated = original.with(added);

    assertThat(updated.events()).containsExactly(e1, added, e3);
    assertThat(original.events()).containsExactly(e1, e3);
    assertThat(updated).isNotSameAs(original);
  }

  @Test
  void with_rejects_same_date_and_type() {
    var calendar = new EventCalendar(List.of(event(ID1, APRIL_10, ScheduledEventType.EARNINGS)));

    assertThatThrownBy(() -> calendar.with(event(ID2, APRIL_10, ScheduledEventType.EARNINGS)))
        .satisfies(EventCalendarTest::assertDateConflict);
  }

  @Test
  void with_rejects_an_existing_id() {
    var calendar = new EventCalendar(List.of(event(ID1, JAN_5, ScheduledEventType.NEWS)));

    assertThatThrownBy(() -> calendar.with(event(ID1, APRIL_10, ScheduledEventType.MACRO)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void replacing_changes_date_type_and_move_keeping_the_id() {
    var e1 = event(ID1, JAN_5, ScheduledEventType.NEWS, 0.02);
    var e2 = event(ID2, APRIL_10, ScheduledEventType.MACRO);
    var original = new EventCalendar(List.of(e1, e2));
    var replacement = event(ID1, LocalDate.of(2026, 6, 1), ScheduledEventType.CORPORATE, 0.2);

    var updated = original.replacing(replacement);

    assertThat(updated.events()).containsExactly(e2, replacement);
    assertThat(original.events()).containsExactly(e1, e2);
  }

  @Test
  void replacing_an_event_onto_its_own_date_and_type_is_allowed() {
    var e1 = event(ID1, APRIL_10, ScheduledEventType.EARNINGS, 0.05);
    var replacement = event(ID1, APRIL_10, ScheduledEventType.EARNINGS, 0.08);

    var updated = new EventCalendar(List.of(e1)).replacing(replacement);

    assertThat(updated.events()).containsExactly(replacement);
  }

  @Test
  void replacing_onto_another_event_with_same_date_and_type_is_rejected() {
    var calendar =
        new EventCalendar(
            List.of(
                event(ID1, JAN_5, ScheduledEventType.EARNINGS),
                event(ID2, APRIL_10, ScheduledEventType.EARNINGS)));

    assertThatThrownBy(() -> calendar.replacing(event(ID1, APRIL_10, ScheduledEventType.EARNINGS)))
        .satisfies(EventCalendarTest::assertDateConflict);
  }

  @Test
  void replacing_or_removing_an_unknown_id_throws() {
    var calendar = new EventCalendar(List.of(event(ID1, JAN_5, ScheduledEventType.NEWS)));

    assertThatThrownBy(() -> calendar.replacing(event(ID4, JAN_5, ScheduledEventType.MACRO)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> calendar.without(ID4)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> EventCalendar.empty().without(ID1))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void without_removes_only_that_event() {
    var e1 = event(ID1, JAN_5, ScheduledEventType.NEWS);
    var e2 = event(ID2, APRIL_10, ScheduledEventType.MACRO);
    var original = new EventCalendar(List.of(e1, e2));

    var updated = original.without(ID1);

    assertThat(updated.events()).containsExactly(e2);
    assertThat(original.events()).containsExactly(e1, e2);
  }

  @Test
  void find_returns_the_event_or_empty() {
    var e1 = event(ID1, JAN_5, ScheduledEventType.NEWS);
    var calendar = new EventCalendar(List.of(e1));

    assertThat(calendar.find(ID1)).contains(e1);
    assertThat(calendar.find(ID2)).isEmpty();
  }

  @Test
  void moves_map_every_event_in_calendar_order() {
    var macro = event(ID2, APRIL_10, ScheduledEventType.MACRO, 0.03);
    var earnings = event(ID1, APRIL_10, ScheduledEventType.EARNINGS, 0.05);

    var moves = new EventCalendar(List.of(macro, earnings)).moves();

    assertThat(moves)
        .containsExactly(
            new ScheduledEventMove(APRIL_10, 0.05), new ScheduledEventMove(APRIL_10, 0.03));
  }
}
