package com.simulator.persistence.sqlite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.simulator.domain.rates.RatePoint;
import com.simulator.domain.rates.RateSeries;
import com.simulator.support.TestDatabase;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;

class SqliteRateCurveStoreTest {

  private static final LocalDate DEC_14 = LocalDate.of(2026, 12, 14);
  private static final LocalDate DEC_15 = LocalDate.of(2026, 12, 15);

  @TempDir Path directory;

  private TestDatabase database;
  private SqliteRateCurveStore store;

  @BeforeEach
  void openDatabase() {
    database = TestDatabase.open(directory);
    store = new SqliteRateCurveStore(database.jdbc(), database.transactions());
  }

  private static RatePoint point(LocalDate date, RateSeries series, double rate) {
    return new RatePoint(date, series, rate);
  }

  @Test
  void saves_and_reads_points_bit_for_bit() {
    List<RatePoint> points =
        List.of(RateSeries.IRX.point(DEC_15, 42.72), RateSeries.FVX.point(DEC_15, 46.73));

    store.saveAll(points);

    assertThat(store.findAll()).containsExactlyInAnyOrderElementsOf(points);
  }

  @Test
  void reads_in_date_then_series_order() {
    RatePoint irxLate = point(DEC_15, RateSeries.IRX, 0.043);
    RatePoint fvxLate = point(DEC_15, RateSeries.FVX, 0.046);
    RatePoint irxEarly = point(DEC_14, RateSeries.IRX, 0.042);
    RatePoint fvxEarly = point(DEC_14, RateSeries.FVX, 0.045);

    store.saveAll(List.of(irxLate, irxEarly, fvxLate, fvxEarly));

    assertThat(store.findAll()).containsExactly(fvxEarly, irxEarly, fvxLate, irxLate);
  }

  @Test
  void same_date_and_series_replaces_the_point() {
    store.saveAll(List.of(point(DEC_15, RateSeries.IRX, 0.043)));
    store.saveAll(List.of(point(DEC_15, RateSeries.IRX, 0.044)));

    assertThat(store.findAll()).containsExactly(point(DEC_15, RateSeries.IRX, 0.044));
    assertThat(database.countRows("rate_curve_point")).isEqualTo(1);
  }

  @Test
  void stores_the_tenor_of_the_series() {
    store.saveAll(
        List.of(point(DEC_15, RateSeries.IRX, 0.043), point(DEC_15, RateSeries.FVX, 0.046)));

    assertThat(tenorOf("IRX")).isEqualTo(91.0 / 365.0);
    assertThat(tenorOf("FVX")).isEqualTo(5.0);
  }

  private double tenorOf(String series) {
    return database
        .jdbc()
        .sql("SELECT tenor_years FROM rate_curve_point WHERE series = ?")
        .param(series)
        .query(Double.class)
        .list()
        .get(0);
  }

  @Test
  void save_is_atomic() {
    TransactionOperations failingAtTheEnd =
        new TransactionOperations() {
          @Override
          public <T> T execute(TransactionCallback<T> action) {
            return database
                .transactions()
                .execute(status -> {
                  action.doInTransaction(status);
                  throw new IllegalStateException("boom");
                });
          }
        };
    SqliteRateCurveStore failing = new SqliteRateCurveStore(database.jdbc(), failingAtTheEnd);

    assertThatThrownBy(() ->
            failing.saveAll(
                List.of(
                    point(DEC_15, RateSeries.IRX, 0.043), point(DEC_15, RateSeries.FVX, 0.046))))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("boom");

    assertThat(database.countRows("rate_curve_point")).isZero();
  }

  @Test
  void survives_a_restart() {
    List<RatePoint> points =
        List.of(RateSeries.FVX.point(DEC_15, 46.73), RateSeries.IRX.point(DEC_15, 42.72));
    store.saveAll(points);

    TestDatabase reopened = TestDatabase.open(directory);
    SqliteRateCurveStore restarted =
        new SqliteRateCurveStore(reopened.jdbc(), reopened.transactions());

    assertThat(restarted.findAll()).containsExactlyElementsOf(points);
  }

  @Test
  void unknown_series_in_the_database_fails_clearly() {
    database
        .jdbc()
        .sql(
            "INSERT INTO rate_curve_point (date, series, tenor_years, rate)"
                + " VALUES ('2026-12-15', 'TNX', 10.0, 0.04)")
        .update();

    assertThatThrownBy(() -> store.findAll())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("TNX");
  }

  @Test
  void empty_list_is_a_no_op() {
    store.saveAll(List.of());

    assertThat(store.findAll()).isEmpty();
    assertThat(database.countRows("rate_curve_point")).isZero();
  }
}
