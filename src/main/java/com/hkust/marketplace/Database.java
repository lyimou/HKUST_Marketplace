package com.hkust.marketplace;

import java.nio.file.*;
import java.sql.*;
import java.util.*;

final class Database {
  private final String url;

  interface Work<T> {
    T run(Connection connection) throws Exception;
  }

  Database(Path path) {
    try {
      Files.createDirectories(path.toAbsolutePath().getParent());
      url = "jdbc:sqlite:" + path.toAbsolutePath();
      try (Connection c = open();
          Statement s = c.createStatement()) {
        s.execute("PRAGMA journal_mode=WAL");
        String schema =
            new String(
                Objects.requireNonNull(getClass().getResourceAsStream("/schema.sql"))
                    .readAllBytes(),
                java.nio.charset.StandardCharsets.UTF_8);
        for (String sql : schema.split(";")) if (!sql.isBlank()) s.execute(sql);
        migrateSchema(c);
      }
    } catch (Exception e) {
      throw new IllegalStateException("Cannot initialize database", e);
    }
  }

  /**
   * Add missing schema fields once when opening an existing marketplace database.
   *
   * <pre>
   * Args:
   * - connection: The initialized database connection, outside another transaction.
   *
   * Returns:
   * - No value; existing accounts and deals are retained. No seller receipts are inferred.
   * </pre>
   */
  private void migrateSchema(Connection connection) throws SQLException {
    try (Statement statement = connection.createStatement()) {
      statement.execute("BEGIN IMMEDIATE");
      try {
        boolean present =
            query(connection, "PRAGMA table_info(users)").stream()
                .anyMatch(column -> column.is("name", "admin_level"));
        if (!present) {
          statement.execute(
              "ALTER TABLE users ADD COLUMN admin_level TEXT NOT NULL DEFAULT 'ADMIN' CHECK(admin_level IN ('ADMIN','SUPER_ADMIN'))");
          statement.execute(
              "UPDATE users SET admin_level='SUPER_ADMIN' WHERE id=(SELECT id FROM users WHERE role='ADMIN' ORDER BY CASE WHEN status='ACTIVE' THEN 0 ELSE 1 END,id LIMIT 1)");
        }
        if (query(connection, "PRAGMA table_info(deals)").stream()
            .noneMatch(column -> column.is("name", "return_confirmed_at"))) {
          statement.execute("ALTER TABLE deals ADD COLUMN return_confirmed_at INTEGER");
        }
        statement.execute("COMMIT");
      } catch (SQLException | RuntimeException error) {
        statement.execute("ROLLBACK");
        throw error;
      }
    }
  }

  private Connection open() throws SQLException {
    Connection c = DriverManager.getConnection(url);
    try (Statement s = c.createStatement()) {
      s.execute("PRAGMA foreign_keys=ON");
      s.execute("PRAGMA busy_timeout=15000");
    }
    return c;
  }

  /**
   * Execute one atomic business operation under SQLite's cross-process writer lock.
   *
   * <pre>
   * Args:
   * - work: Validations and writes that must commit together.
   *
   * Returns:
   * - The committed operation result.
   * </pre>
   */
  <T> T transaction(Work<T> work) {
    try (Connection c = open();
        Statement s = c.createStatement()) {
      s.execute("BEGIN IMMEDIATE");
      try {
        T result = work.run(c);
        s.execute("COMMIT");
        return result;
      } catch (Exception e) {
        s.execute("ROLLBACK");
        if (e instanceof IllegalArgumentException a) throw a;
        throw new IllegalStateException("Database operation failed: " + e.getMessage(), e);
      }
    } catch (SQLException e) {
      throw new IllegalStateException("Database is unavailable: " + e.getMessage(), e);
    }
  }

  static List<Row> query(Connection c, String sql, Object... args) throws SQLException {
    try (PreparedStatement p = c.prepareStatement(sql)) {
      bind(p, args);
      try (ResultSet rs = p.executeQuery()) {
        List<Row> rows = new ArrayList<>();
        while (rs.next()) {
          Row row = new Row();
          for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++)
            row.put(rs.getMetaData().getColumnLabel(i), rs.getObject(i));
          rows.add(row);
        }
        return rows;
      }
    }
  }

  static Row one(Connection c, String sql, Object... args) throws SQLException {
    List<Row> rows = query(c, sql, args);
    if (rows.isEmpty())
      throw new IllegalArgumentException("Record not found or no longer available.");
    return rows.getFirst();
  }

  static long scalar(Connection c, String sql, Object... args) throws SQLException {
    return ((Number) one(c, sql, args).values().iterator().next()).longValue();
  }

  static long execute(Connection c, String sql, Object... args) throws SQLException {
    try (PreparedStatement p = c.prepareStatement(sql)) {
      bind(p, args);
      return p.executeUpdate();
    }
  }

  static long insert(Connection c, String sql, Object... args) throws SQLException {
    execute(c, sql, args);
    return scalar(c, "SELECT last_insert_rowid()");
  }

  private static void bind(PreparedStatement p, Object[] args) throws SQLException {
    for (int i = 0; i < args.length; i++) p.setObject(i + 1, args[i]);
  }
}
