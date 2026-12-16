package com.simulator.persistence.sqlite;

import com.simulator.domain.port.RateCurveRepository;
import com.simulator.domain.rates.RatePoint;
import com.simulator.domain.rates.RateSeries;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

public final class SqliteRateCurveStore implements RateCurveRepository {

  private final JdbcClient jdbc;
  private final TransactionOperations transactions;

  public SqliteRateCurveStore(JdbcClient jdbc, TransactionOperations transactions) {
    this.jdbc = jdbc;
    this.transactions = transactions;
  }

  @Override
  public void saveAll(List<RatePoint> points) {
    transactions.executeWithoutResult(status -> {
      for (RatePoint point : points) {
        jdbc.sql(
                """
                INSERT INTO rate_curve_point (date, series, tenor_years, rate)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (date, series) DO UPDATE SET
                  tenor_years = excluded.tenor_years, rate = excluded.rate
                """)
            .params(
                point.date().toString(), point.series().name(), point.tenorYears(), point.rate())
            .update();
      }
    });
  }

  @Override
  public List<RatePoint> findAll() {
    return jdbc.sql("SELECT date, series, rate FROM rate_curve_point ORDER BY date, series")
        .query((rs, row) ->
            new RatePoint(
                LocalDate.parse(rs.getString("date")),
                seriesOf(rs.getString("series")),
                rs.getDouble("rate")))
        .list();
  }

  private static RateSeries seriesOf(String series) {
    try {
      return RateSeries.valueOf(series);
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException("unknown rate series '" + series + "'", e);
    }
  }
}
