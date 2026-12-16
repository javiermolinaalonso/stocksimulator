package com.simulator.support;

import com.simulator.persistence.sqlite.SqliteEventCalendarStore;
import com.simulator.persistence.sqlite.SqliteRealTickerStore;
import java.nio.file.Path;
import org.flywaydb.core.Flyway;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * SQLite en un fichero de un directorio temporal con las migraciones reales aplicadas. Abrir dos
 * veces el mismo directorio equivale a reiniciar la aplicación sobre la misma base de datos.
 */
public final class TestDatabase {

  public static final String FILE_NAME = "simulator.db";

  private final JdbcClient jdbc;
  private final TransactionOperations transactions;

  private TestDatabase(DriverManagerDataSource dataSource) {
    this.jdbc = JdbcClient.create(dataSource);
    this.transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
  }

  public static TestDatabase open(Path directory) {
    return openUpTo(directory, "latest");
  }

  // Deja la base en una versión anterior, como la de un usuario que aún no ha actualizado; un
  // open() posterior sobre el mismo directorio aplica las migraciones que falten.
  public static TestDatabase openUpTo(Path directory, String version) {
    DriverManagerDataSource dataSource =
        new DriverManagerDataSource("jdbc:sqlite:" + directory.resolve(FILE_NAME));
    Flyway.configure()
        .dataSource(dataSource)
        .locations("classpath:db/migration")
        .target(version)
        .load()
        .migrate();
    return new TestDatabase(dataSource);
  }

  public JdbcClient jdbc() {
    return jdbc;
  }

  public TransactionOperations transactions() {
    return transactions;
  }

  public SqliteRealTickerStore store() {
    return new SqliteRealTickerStore(jdbc, transactions);
  }

  public SqliteEventCalendarStore eventStore() {
    return new SqliteEventCalendarStore(jdbc, transactions);
  }

  public long countRows(String table) {
    return jdbc.sql("SELECT COUNT(*) FROM " + table).query(Long.class).single();
  }
}
