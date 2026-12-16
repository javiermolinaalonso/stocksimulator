package com.simulator.persistence;

import static com.simulator.support.TestMarketData.id;
import static com.simulator.support.TestMarketData.imported;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.event.ScheduledEvent;
import com.simulator.domain.event.ScheduledEventType;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.support.TestDatabase;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataAccessException;

class EventCalendarStoreTest {

  private static final UUID APPLE = id(1);
  private static final UUID SIMULATED = id(9);
  private static final AssetOrigin IMPORTED = new AssetOrigin.Imported("AAPL", "Apple Inc.", "USD");

  private static final ScheduledEvent EARNINGS =
      new ScheduledEvent(id(101), LocalDate.of(2025, 1, 6), ScheduledEventType.EARNINGS, 0.05);
  private static final ScheduledEvent MACRO =
      new ScheduledEvent(id(102), LocalDate.of(2025, 2, 3), ScheduledEventType.MACRO, 0.1);

  @TempDir Path directory;

  private TestDatabase database;
  private EventCalendarStore calendars;

  @BeforeEach
  void openDatabase() {
    database = TestDatabase.open(directory);
    database.store().save(imported(APPLE, "AAPL"));
    calendars = new EventCalendarStore(database.eventStore());
  }

  // Cada store nuevo sobre el mismo fichero equivale a un reinicio de la aplicación.
  private EventCalendarStore restart() {
    return new EventCalendarStore(TestDatabase.open(directory).eventStore());
  }

  @Test
  void unknown_asset_is_empty() {
    assertThat(calendars.findByAsset(id(42))).isEmpty();
  }

  @Test
  void simulated_calendar_lives_only_in_memory() {
    calendars.replace(SIMULATED, AssetOrigin.SIMULATED, List.of(EARNINGS, MACRO));

    assertThat(calendars.findByAsset(SIMULATED)).contains(List.of(EARNINGS, MACRO));
    assertThat(database.countRows("scheduled_event")).isZero();
  }

  @Test
  void simulated_calendar_is_lost_when_a_new_store_is_created() {
    calendars.replace(SIMULATED, AssetOrigin.SIMULATED, List.of(EARNINGS));

    assertThat(restart().findByAsset(SIMULATED)).isEmpty();
  }

  @Test
  void imported_calendar_goes_to_disk_and_memory() {
    calendars.replace(APPLE, IMPORTED, List.of(EARNINGS, MACRO));

    assertThat(calendars.findByAsset(APPLE)).contains(List.of(EARNINGS, MACRO));
    assertThat(database.countRows("scheduled_event")).isEqualTo(2);
    assertThat(database.eventStore().findAll().get(APPLE)).containsExactly(EARNINGS, MACRO);
  }

  @Test
  void replace_overwrites_the_previous_calendar_of_the_asset() {
    calendars.replace(APPLE, IMPORTED, List.of(EARNINGS, MACRO));

    calendars.replace(APPLE, IMPORTED, List.of(MACRO));

    assertThat(calendars.findByAsset(APPLE)).contains(List.of(MACRO));
    assertThat(database.countRows("scheduled_event")).isEqualTo(1);
  }

  @Test
  void edited_to_empty_is_not_unknown() {
    calendars.replace(APPLE, IMPORTED, List.of());
    calendars.replace(SIMULATED, AssetOrigin.SIMULATED, List.of());

    assertThat(calendars.findByAsset(APPLE)).contains(List.of());
    assertThat(calendars.findByAsset(SIMULATED)).contains(List.of());
  }

  @Test
  void deleting_the_last_event_leaves_an_empty_list_in_memory_but_nothing_on_disk() {
    calendars.replace(APPLE, IMPORTED, List.of(EARNINGS));

    calendars.replace(APPLE, IMPORTED, List.of());

    assertThat(calendars.findByAsset(APPLE)).contains(List.of());
    assertThat(database.countRows("scheduled_event")).isZero();
  }

  @Test
  void loads_imported_calendars_at_construction() {
    calendars.replace(APPLE, IMPORTED, List.of(EARNINGS, MACRO));

    assertThat(restart().findByAsset(APPLE)).contains(List.of(EARNINGS, MACRO));
  }

  @Test
  void imported_and_simulated_calendars_do_not_interfere() {
    calendars.replace(APPLE, IMPORTED, List.of(EARNINGS));
    calendars.replace(SIMULATED, AssetOrigin.SIMULATED, List.of(MACRO));

    assertThat(calendars.findByAsset(APPLE)).contains(List.of(EARNINGS));
    assertThat(calendars.findByAsset(SIMULATED)).contains(List.of(MACRO));
    assertThat(database.countRows("scheduled_event")).isEqualTo(1);
  }

  @Test
  void disk_is_written_first() {
    calendars.replace(APPLE, IMPORTED, List.of(EARNINGS));
    database.jdbc().sql("DROP TABLE scheduled_event").update();

    assertThatThrownBy(() -> calendars.replace(APPLE, IMPORTED, List.of(MACRO)))
        .isInstanceOf(DataAccessException.class);

    assertThat(calendars.findByAsset(APPLE)).contains(List.of(EARNINGS));
  }

  @Test
  void a_failed_first_write_leaves_the_asset_unknown() {
    database.jdbc().sql("DROP TABLE scheduled_event").update();

    assertThatThrownBy(() -> calendars.replace(APPLE, IMPORTED, List.of(EARNINGS)))
        .isInstanceOf(DataAccessException.class);

    assertThat(calendars.findByAsset(APPLE)).isEmpty();
  }
}
