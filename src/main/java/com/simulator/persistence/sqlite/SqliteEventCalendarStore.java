package com.simulator.persistence.sqlite;

import com.simulator.domain.event.ScheduledEvent;
import com.simulator.domain.event.ScheduledEventType;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

public final class SqliteEventCalendarStore {

  private final JdbcClient jdbc;
  private final TransactionOperations transactions;

  public SqliteEventCalendarStore(JdbcClient jdbc, TransactionOperations transactions) {
    this.jdbc = jdbc;
    this.transactions = transactions;
  }

  public void replace(UUID assetId, List<ScheduledEvent> events) {
    String ticker = assetId.toString();
    transactions.executeWithoutResult(status -> {
      jdbc.sql("DELETE FROM scheduled_event WHERE ticker_id = ?").param(ticker).update();
      for (ScheduledEvent event : events) {
        jdbc.sql(
                """
                INSERT INTO scheduled_event (id, ticker_id, date, type, expected_move)
                VALUES (?, ?, ?, ?, ?)
                """)
            .params(
                event.id().toString(),
                ticker,
                event.date().toString(),
                event.type().name(),
                event.expectedMove())
            .update();
      }
    });
  }

  public Map<UUID, List<ScheduledEvent>> findAll() {
    Map<UUID, List<ScheduledEvent>> byAsset = new LinkedHashMap<>();
    jdbc.sql(
            """
            SELECT id, ticker_id, date, type, expected_move
            FROM scheduled_event ORDER BY date, type, id
            """)
        .query((rs, row) -> {
          String id = rs.getString("id");
          ScheduledEvent event =
              new ScheduledEvent(
                  UUID.fromString(id),
                  LocalDate.parse(rs.getString("date")),
                  typeOf(id, rs.getString("type")),
                  rs.getDouble("expected_move"));
          byAsset
              .computeIfAbsent(UUID.fromString(rs.getString("ticker_id")), k -> new ArrayList<>())
              .add(event);
          return event;
        })
        .list();
    return byAsset;
  }

  private static ScheduledEventType typeOf(String eventId, String type) {
    try {
      return ScheduledEventType.valueOf(type);
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException(
          "unknown scheduled event type '" + type + "' for event " + eventId, e);
    }
  }
}
