package com.simulator.persistence.sqlite;

import com.simulator.domain.market.ImportedSeries;
import com.simulator.domain.model.AssetOrigin;
import com.simulator.domain.model.Candle;
import com.simulator.domain.model.SimulationResult;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

public final class SqliteRealTickerStore {

  private final JdbcClient jdbc;
  private final TransactionOperations transactions;

  public SqliteRealTickerStore(JdbcClient jdbc, TransactionOperations transactions) {
    this.jdbc = jdbc;
    this.transactions = transactions;
  }

  public void save(SimulationResult result) {
    if (!(result.origin() instanceof AssetOrigin.Imported origin)) {
      throw new IllegalArgumentException("only imported assets are stored: " + result.id());
    }
    String id = result.id().toString();
    List<Candle> candles = result.paths().getFirst().candles();
    transactions.executeWithoutResult(status -> {
      // El upsert no toca position: reimportar conserva el lugar en la watchlist.
      jdbc.sql(
              """
              INSERT INTO real_ticker (id, position, ticker, symbol, name, currency)
              VALUES (?, (SELECT COALESCE(MAX(position), -1) + 1 FROM real_ticker), ?, ?, ?, ?)
              ON CONFLICT (id) DO UPDATE SET
                ticker = excluded.ticker,
                symbol = excluded.symbol,
                name = excluded.name,
                currency = excluded.currency
              """)
          .params(id, result.config().ticker(), origin.symbol(), origin.name(), origin.currency())
          .update();
      jdbc.sql("DELETE FROM real_ticker_candle WHERE ticker_id = ?").param(id).update();
      for (Candle candle : candles) {
        jdbc.sql(
                """
                INSERT INTO real_ticker_candle (ticker_id, date, open, high, low, close, volume)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """)
            .params(
                id,
                candle.date().toString(),
                candle.open(),
                candle.high(),
                candle.low(),
                candle.close(),
                candle.volume())
            .update();
      }
    });
  }

  public List<SimulationResult> findAll() {
    return jdbc.sql("SELECT id, ticker, symbol, name, currency FROM real_ticker ORDER BY position")
        .query((rs, row) -> {
          UUID id = UUID.fromString(rs.getString("id"));
          AssetOrigin.Imported origin =
              new AssetOrigin.Imported(
                  rs.getString("symbol"), rs.getString("name"), rs.getString("currency"));
          return ImportedSeries.toResult(id, rs.getString("ticker"), origin, candles(id));
        })
        .list();
  }

  private List<Candle> candles(UUID id) {
    return jdbc.sql(
            """
            SELECT date, open, high, low, close, volume
            FROM real_ticker_candle WHERE ticker_id = ? ORDER BY date
            """)
        .param(id.toString())
        .query((rs, row) ->
            new Candle(
                LocalDate.parse(rs.getString("date")),
                rs.getDouble("open"),
                rs.getDouble("high"),
                rs.getDouble("low"),
                rs.getDouble("close"),
                rs.getLong("volume")))
        .list();
  }
}
