package com.galactic.flagit;

import java.io.File;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

public class DatabaseManager {

    public enum StorageType { FILE, SQLITE, MYSQL }

    // A single JDBC connection is not thread-safe, and every caller runs off the
    // main thread, so all database work is serialised through this lock.
    private static final Object LOCK = new Object();

    private static final long ERROR_LOG_INTERVAL_MS = 60_000L;

    private static volatile Connection connection;
    private static volatile StorageType storageType = StorageType.FILE;
    private static long lastConnectionErrorLog;

    public static StorageType getStorageType() {
        return storageType;
    }

    public static void connect() {
        synchronized (LOCK) {
            Main plugin = Main.getInstance();

            String storageStr = plugin.getConfig().getString("storage", null);
            if (storageStr != null) {
                switch (storageStr.toLowerCase()) {
                    case "mysql" -> storageType = StorageType.MYSQL;
                    case "sqlite" -> storageType = StorageType.SQLITE;
                    default -> storageType = StorageType.FILE;
                }
            } else {
                // Legacy config support: check mysql.enabled
                if (plugin.getConfig().getBoolean("mysql.enabled", false)) {
                    storageType = StorageType.MYSQL;
                } else {
                    storageType = StorageType.FILE;
                }
            }

            if (storageType == StorageType.FILE) {
                plugin.getLogger().info("Using file-based logging (no database).");
                return;
            }

            try {
                openConnection();
                createTables();
                plugin.getLogger().info("Connected to " + storageType + "!");
            } catch (Exception e) {
                plugin.getLogger().severe("Failed to connect to " + storageType + ": " + e.getMessage());
                if (storageType == StorageType.SQLITE) {
                    plugin.getLogger().info("Falling back to file-based logging.");
                    storageType = StorageType.FILE;
                } else {
                    plugin.getLogger().warning(
                            "Reports will not be stored until MySQL is reachable. "
                                    + "The connection is retried on every database operation.");
                }
            }
        }
    }

    // Closes the current connection and re-reads the storage settings from config.
    public static void reload() {
        synchronized (LOCK) {
            closeQuietly();
            lastConnectionErrorLog = 0L;
            connect();
        }
    }

    private static void openConnection() throws Exception {
        if (storageType == StorageType.SQLITE) {
            connectSQLite();
        } else {
            connectMySQL();
        }
    }

    private static void connectSQLite() throws Exception {
        Class.forName("org.sqlite.JDBC");
        File dataFolder = Main.getInstance().getDataFolder();
        if (!dataFolder.exists()) dataFolder.mkdirs();
        String fileName = Main.getInstance().getConfig().getString("sqlite.file", "reports.db");
        String path = new File(dataFolder, fileName).getAbsolutePath();
        connection = DriverManager.getConnection("jdbc:sqlite:" + path);
    }

    private static void connectMySQL() throws SQLException {
        // DriverManager only auto-discovers drivers visible to the system class
        // loader, so a driver supplied by the plugin's library loader has to be
        // registered explicitly or getConnection() fails with "No suitable
        // driver found".
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("MySQL JDBC driver is not on the classpath", e);
        }

        Main plugin = Main.getInstance();
        String host = plugin.getConfig().getString("mysql.host", "localhost");
        String port = plugin.getConfig().getString("mysql.port", "3306");
        String database = plugin.getConfig().getString("mysql.database", "reportsystem");
        String username = plugin.getConfig().getString("mysql.username", "root");
        String password = plugin.getConfig().getString("mysql.password", "");

        connection = DriverManager.getConnection(
                "jdbc:mysql://" + host + ":" + port + "/" + database
                        + "?autoReconnect=true&useSSL=false&allowPublicKeyRetrieval=true"
                        + "&connectTimeout=5000&socketTimeout=30000",
                username, password);
    }

    private static void createTables() throws SQLException {
        if (storageType == StorageType.SQLITE) {
            executeSql(
                    "CREATE TABLE IF NOT EXISTS player_reports ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                            + "reporter TEXT NOT NULL,"
                            + "reported TEXT NOT NULL,"
                            + "reason TEXT NOT NULL,"
                            + "category TEXT DEFAULT 'other',"
                            + "status TEXT DEFAULT 'OPEN',"
                            + "timestamp DATETIME DEFAULT CURRENT_TIMESTAMP"
                            + ");",
                    "CREATE INDEX IF NOT EXISTS idx_reported ON player_reports(reported);",
                    "CREATE TABLE IF NOT EXISTS bug_reports ("
                            + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                            + "reporter TEXT NOT NULL,"
                            + "description TEXT NOT NULL,"
                            + "timestamp DATETIME DEFAULT CURRENT_TIMESTAMP"
                            + ");"
            );
        } else {
            executeSql(
                    "CREATE TABLE IF NOT EXISTS player_reports ("
                            + "id INT AUTO_INCREMENT PRIMARY KEY,"
                            + "reporter VARCHAR(16) NOT NULL,"
                            + "reported VARCHAR(16) NOT NULL,"
                            + "reason TEXT NOT NULL,"
                            + "category VARCHAR(32) DEFAULT 'other',"
                            + "status VARCHAR(16) DEFAULT 'OPEN',"
                            + "timestamp DATETIME DEFAULT CURRENT_TIMESTAMP,"
                            + "INDEX idx_reported (reported)"
                            + ");",
                    "CREATE TABLE IF NOT EXISTS bug_reports ("
                            + "id INT AUTO_INCREMENT PRIMARY KEY,"
                            + "reporter VARCHAR(16) NOT NULL,"
                            + "description TEXT NOT NULL,"
                            + "timestamp DATETIME DEFAULT CURRENT_TIMESTAMP"
                            + ");"
            );
        }
    }

    private static void executeSql(String... statements) throws SQLException {
        try (Statement stmt = connection.createStatement()) {
            for (String sql : statements) {
                stmt.execute(sql);
            }
        }
    }

    // Must be called with LOCK held. Reconnects (and recreates tables) if the
    // initial connect failed or the connection has since dropped.
    private static boolean ensureConnection() {
        try {
            if (connection != null && !connection.isClosed()) {
                if (storageType == StorageType.SQLITE || connection.isValid(3)) {
                    return true;
                }
            }
            closeQuietly();
            openConnection();
            createTables();
            return connection != null && !connection.isClosed();
        } catch (Exception e) {
            logConnectionError(e);
            return false;
        }
    }

    private static boolean ready() {
        return isDatabaseStorage() && ensureConnection();
    }

    private static void logConnectionError(Exception e) {
        long now = System.currentTimeMillis();
        if (now - lastConnectionErrorLog < ERROR_LOG_INTERVAL_MS) return;
        lastConnectionErrorLog = now;
        Main.getInstance().getLogger().log(Level.SEVERE,
                "Database connection unavailable (" + storageType + ")", e);
    }

    // Returns the generated report ID, or -1 on failure
    public static int savePlayerReport(String reporter, String reported, String reason, String category) {
        synchronized (LOCK) {
            if (!ready()) return -1;
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO player_reports (reporter, reported, reason, category) VALUES (?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, reporter);
                ps.setString(2, reported);
                ps.setString(3, reason);
                ps.setString(4, category != null ? category : "other");
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) return keys.getInt(1);
                }
            } catch (SQLException e) {
                Main.getInstance().getLogger().log(Level.SEVERE, "Failed to save player report", e);
            }
            return -1;
        }
    }

    public static void saveBugReport(String reporter, String description) {
        synchronized (LOCK) {
            if (!ready()) return;
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO bug_reports (reporter, description) VALUES (?, ?)")) {
                ps.setString(1, reporter);
                ps.setString(2, description);
                ps.executeUpdate();
            } catch (SQLException e) {
                Main.getInstance().getLogger().log(Level.SEVERE, "Failed to save bug report", e);
            }
        }
    }

    public static int getReportCount(String playerName) {
        synchronized (LOCK) {
            if (!ready()) return 0;
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT COUNT(*) FROM player_reports WHERE reported = ?")) {
                ps.setString(1, playerName);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return rs.getInt(1);
                }
            } catch (SQLException e) {
                Main.getInstance().getLogger().log(Level.SEVERE, "Failed to get report count", e);
            }
            return 0;
        }
    }

    public static Report getReportById(int id) {
        synchronized (LOCK) {
            if (!ready()) return null;
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT * FROM player_reports WHERE id = ?")) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return mapReport(rs);
                }
            } catch (SQLException e) {
                Main.getInstance().getLogger().log(Level.SEVERE, "Failed to get report by ID", e);
            }
            return null;
        }
    }

    public static List<Report> getReports(int page, int perPage) {
        synchronized (LOCK) {
            List<Report> results = new ArrayList<>();
            if (!ready()) return results;
            int offset = (page - 1) * perPage;
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT * FROM player_reports ORDER BY id DESC LIMIT ? OFFSET ?")) {
                ps.setInt(1, perPage);
                ps.setInt(2, offset);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        results.add(mapReport(rs));
                    }
                }
            } catch (SQLException e) {
                Main.getInstance().getLogger().log(Level.SEVERE, "Failed to get reports", e);
            }
            return results;
        }
    }

    public static int getTotalReportCount() {
        synchronized (LOCK) {
            if (!ready()) return 0;
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT COUNT(*) FROM player_reports")) {
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return rs.getInt(1);
                }
            } catch (SQLException e) {
                Main.getInstance().getLogger().log(Level.SEVERE, "Failed to get total report count", e);
            }
            return 0;
        }
    }

    public static boolean updateReportStatus(int id, String status) {
        synchronized (LOCK) {
            if (!ready()) return false;
            try (PreparedStatement ps = connection.prepareStatement(
                    "UPDATE player_reports SET status = ? WHERE id = ?")) {
                ps.setString(1, status.toUpperCase());
                ps.setInt(2, id);
                return ps.executeUpdate() > 0;
            } catch (SQLException e) {
                Main.getInstance().getLogger().log(Level.SEVERE, "Failed to update report status", e);
            }
            return false;
        }
    }

    public static int purgeReportsByPlayer(String playerName) {
        synchronized (LOCK) {
            if (!ready()) return 0;
            try (PreparedStatement ps = connection.prepareStatement(
                    "DELETE FROM player_reports WHERE reported = ?")) {
                ps.setString(1, playerName);
                return ps.executeUpdate();
            } catch (SQLException e) {
                Main.getInstance().getLogger().log(Level.SEVERE, "Failed to purge reports", e);
            }
            return 0;
        }
    }

    public static int purgeOldReports(int days) {
        synchronized (LOCK) {
            if (!ready()) return 0;
            // days is parsed and range-checked by the caller before it gets here
            String sql;
            if (storageType == StorageType.MYSQL) {
                sql = "DELETE FROM player_reports WHERE timestamp < DATE_SUB(NOW(), INTERVAL " + days + " DAY)";
            } else {
                sql = "DELETE FROM player_reports WHERE timestamp < datetime('now', '-" + days + " days')";
            }
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                return ps.executeUpdate();
            } catch (SQLException e) {
                Main.getInstance().getLogger().log(Level.SEVERE, "Failed to purge old reports", e);
            }
            return 0;
        }
    }

    private static Report mapReport(ResultSet rs) throws SQLException {
        return new Report(
                rs.getInt("id"),
                rs.getString("reporter"),
                rs.getString("reported"),
                rs.getString("reason"),
                rs.getString("category"),
                rs.getString("status"),
                rs.getString("timestamp")
        );
    }

    public static void disconnect() {
        synchronized (LOCK) {
            closeQuietly();
        }
    }

    private static void closeQuietly() {
        if (connection == null) return;
        try {
            connection.close();
        } catch (SQLException e) {
            Main.getInstance().getLogger().log(Level.WARNING, "Failed to close database connection", e);
        } finally {
            connection = null;
        }
    }

    public static boolean isConnected() {
        Connection conn = connection;
        try {
            return conn != null && !conn.isClosed();
        } catch (SQLException e) {
            return false;
        }
    }

    public static boolean isDatabaseStorage() {
        return storageType != StorageType.FILE;
    }
}
