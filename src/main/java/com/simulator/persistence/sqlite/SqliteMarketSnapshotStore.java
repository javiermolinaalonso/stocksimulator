package com.simulator.persistence.sqlite;

import com.simulator.domain.calibration.MarketOptionQuote;
import com.simulator.domain.calibration.MarketSnapshot;
import com.simulator.domain.option.OptionType;
import com.simulator.domain.port.MarketSnapshotRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionOperations;

public final class SqliteMarketSnapshotStore implements MarketSnapshotRepository {

  private final JdbcClient jdbc;
  private final TransactionOperations transactions;

  public SqliteMarketSnapshotStore(JdbcClient jdbc, TransactionOperations transactions) {
    this.jdbc = jdbc;
    this.transactions = transactions;
  }

  @Override
  public void replace(MarketSnapshot snapshot) {
    String symbol = snapshot.symbol();
    String date = snapshot.date().toString();
    transactions.executeWithoutResult(status -> {
      jdbc.sql("DELETE FROM option_snapshot_contract WHERE symbol = ? AND date = ?")
          .params(symbol, date)
          .update();
      jdbc.sql("DELETE FROM option_snapshot WHERE symbol = ? AND date = ?")
          .params(symbol, date)
          .update();
      jdbc.sql(
              """
              INSERT INTO option_snapshot (symbol, date, spot, dividend_yield)
              VALUES (?, ?, ?, ?)
              """)
          .params(symbol, date, snapshot.spot(), snapshot.dividendYield())
          .update();
      for (MarketOptionQuote quote : snapshot.contracts()) {
        jdbc.sql(
                """
                INSERT INTO option_snapshot_contract (symbol, date, type, strike, expiry, bid, ask)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """)
            .params(
                symbol,
                date,
                quote.type().name(),
                quote.strike(),
                quote.expiry().toString(),
                quote.bid(),
                quote.ask())
            .update();
      }
    });
  }

  @Override
  public List<MarketSnapshot> findAll() {
    Map<String, List<MarketOptionQuote>> contracts = new HashMap<>();
    jdbc.sql(
            """
            SELECT symbol, date, type, strike, expiry, bid, ask
            FROM option_snapshot_contract
            """)
        .query((rs, row) -> {
          String symbol = rs.getString("symbol");
          String date = rs.getString("date");
          MarketOptionQuote quote =
              new MarketOptionQuote(
                  typeOf(symbol, date, rs.getString("type")),
                  rs.getDouble("strike"),
                  LocalDate.parse(rs.getString("expiry")),
                  rs.getDouble("bid"),
                  rs.getDouble("ask"));
          contracts.computeIfAbsent(key(symbol, date), k -> new ArrayList<>()).add(quote);
          return quote;
        })
        .list();
    return jdbc.sql(
            """
            SELECT symbol, date, spot, dividend_yield
            FROM option_snapshot ORDER BY symbol, date
            """)
        .query((rs, row) -> {
          String symbol = rs.getString("symbol");
          String date = rs.getString("date");
          double dividend = rs.getDouble("dividend_yield");
          Double dividendYield = rs.wasNull() ? null : dividend;
          return new MarketSnapshot(
              symbol,
              LocalDate.parse(date),
              rs.getDouble("spot"),
              dividendYield,
              contracts.getOrDefault(key(symbol, date), List.of()));
        })
        .list();
  }

  private static String key(String symbol, String date) {
    return symbol + '|' + date;
  }

  private static OptionType typeOf(String symbol, String date, String type) {
    try {
      return OptionType.valueOf(type);
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException(
          "unknown option type '" + type + "' for snapshot " + symbol + " " + date, e);
    }
  }
}
