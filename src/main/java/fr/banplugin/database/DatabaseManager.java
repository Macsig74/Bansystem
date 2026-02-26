package fr.banplugin.database;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import fr.banplugin.AdvancedBanSystem;
import fr.banplugin.models.Ban;
import fr.banplugin.models.IPBan;
import fr.banplugin.models.Report;
import fr.banplugin.models.Mute;

import java.io.File;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class DatabaseManager {

    private final AdvancedBanSystem plugin;
    private HikariDataSource dataSource;
    private boolean isShuttingDown = false;

    public DatabaseManager(AdvancedBanSystem plugin) {
        this.plugin = plugin;
    }

    public void initialize() throws SQLException {
        this.isShuttingDown = false;
        HikariConfig config = new HikariConfig();
        String dbType = plugin.getConfigManager().getDatabaseType();

        if (dbType.equalsIgnoreCase("sqlite")) {
            File dbFile = new File(plugin.getDataFolder(), plugin.getConfigManager().getSqliteFile());
            config.setJdbcUrl("jdbc:sqlite:" + dbFile.getAbsolutePath());
            config.setDriverClassName("org.sqlite.JDBC");
            config.setMaximumPoolSize(1);
        } else {
            String host = plugin.getConfigManager().getMysqlHost();
            int port = plugin.getConfigManager().getMysqlPort();
            String database = plugin.getConfigManager().getMysqlDatabase();

            config.setJdbcUrl("jdbc:mysql://" + host + ":" + port + "/" + database);
            config.setUsername(plugin.getConfigManager().getMysqlUsername());
            config.setPassword(plugin.getConfigManager().getMysqlPassword());

            config.setDriverClassName("com.mysql.cj.jdbc.Driver");
            config.setMaximumPoolSize(10);
        }

        config.setConnectionTimeout(5000);
        config.setPoolName("BanSystemPool");
        dataSource = new HikariDataSource(config);
        createTables();
    }

    public void close() {
        this.isShuttingDown = true;
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }

    /**
     * Vérifie si la base de données est prête à recevoir des requêtes.
     */
    public boolean isAvailable() {
        return !isShuttingDown && dataSource != null && !dataSource.isClosed();
    }

    /**
     * Récupère une connexion ou lève une exception silencieuse si le plugin s'arrête.
     */
    public Connection getConnection() throws SQLException {
        if (!isAvailable()) {
            throw new SQLException("Database is closed or shutting down. Request ignored.");
        }
        return dataSource.getConnection();
    }

    private void createTables() throws SQLException {
        boolean isMysql = plugin.getConfigManager().getDatabaseType().equalsIgnoreCase("mysql");

        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE TABLE IF NOT EXISTS bans (id " + (isMysql ? "INT PRIMARY KEY AUTO_INCREMENT" : "INTEGER PRIMARY KEY AUTOINCREMENT") +
                    ", player_uuid VARCHAR(36), player_name VARCHAR(16), staff_uuid VARCHAR(36), staff_name VARCHAR(16), reason TEXT, ban_time BIGINT, expiration_time BIGINT, active BOOLEAN, server_name VARCHAR(50))");

            stmt.execute("CREATE TABLE IF NOT EXISTS ip_bans (id " + (isMysql ? "INT PRIMARY KEY AUTO_INCREMENT" : "INTEGER PRIMARY KEY AUTOINCREMENT") +
                    ", ip_address VARCHAR(45), staff_uuid VARCHAR(36), staff_name VARCHAR(16), reason TEXT, ban_time BIGINT, expiration_time BIGINT, active BOOLEAN)");

            stmt.execute("CREATE TABLE IF NOT EXISTS mutes (id " + (isMysql ? "INT PRIMARY KEY AUTO_INCREMENT" : "INTEGER PRIMARY KEY AUTOINCREMENT") +
                    ", player_uuid VARCHAR(36), player_name VARCHAR(16), staff_uuid VARCHAR(36), staff_name VARCHAR(16), reason TEXT, mute_time BIGINT, expiration_time BIGINT, active BOOLEAN)");

            stmt.execute("CREATE TABLE IF NOT EXISTS reports (id " + (isMysql ? "INT PRIMARY KEY AUTO_INCREMENT" : "INTEGER PRIMARY KEY AUTOINCREMENT") +
                    ", reporter_uuid VARCHAR(36), reporter_name VARCHAR(16), reported_uuid VARCHAR(36), reported_name VARCHAR(16), reason TEXT, report_time BIGINT, handled BOOLEAN, handler_uuid VARCHAR(36), handler_name VARCHAR(16))");
        }
    }

    // ========== GESTION DES BANS ==========

    public void addBan(Ban ban) throws SQLException {
        String sql = "INSERT INTO bans (player_uuid, player_name, staff_uuid, staff_name, reason, ban_time, expiration_time, active, server_name) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setString(1, ban.getPlayerUuid().toString());
            stmt.setString(2, ban.getPlayerName());
            stmt.setString(3, ban.getStaffUuid() != null ? ban.getStaffUuid().toString() : null);
            stmt.setString(4, ban.getStaffName());
            stmt.setString(5, ban.getReason());
            stmt.setLong(6, ban.getBanTime());
            stmt.setLong(7, ban.getExpirationTime());
            stmt.setBoolean(8, ban.isActive());
            stmt.setString(9, ban.getServerName());
            stmt.executeUpdate();
            try (ResultSet rs = stmt.getGeneratedKeys()) {
                if (rs.next()) ban.setId(rs.getInt(1));
            }
        }
    }

    public Ban getActiveBan(UUID uuid) throws SQLException {
        if (!isAvailable()) return null;
        String sql = "SELECT * FROM bans WHERE player_uuid = ? AND active = 1 ORDER BY ban_time DESC LIMIT 1";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return mapBan(rs);
            }
        }
        return null;
    }

    public List<Ban> getAllActiveBans() throws SQLException {
        if (!isAvailable()) return new ArrayList<>();
        List<Ban> bans = new ArrayList<>();
        String sql = "SELECT * FROM bans WHERE active = 1";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql); ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) bans.add(mapBan(rs));
        }
        return bans;
    }

    public void removeBan(UUID uuid) throws SQLException {
        String sql = "UPDATE bans SET active = 0 WHERE player_uuid = ? AND active = 1";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            stmt.executeUpdate();
        }
    }

    public List<Ban> getBanHistory(UUID playerUuid) throws SQLException {
        if (!isAvailable()) return new ArrayList<>();
        List<Ban> history = new ArrayList<>();
        String sql = "SELECT * FROM bans WHERE player_uuid = ? ORDER BY ban_time DESC";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, playerUuid.toString());
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    history.add(mapBan(rs));
                }
            }
        }
        return history;
    }

    // ========== GESTION DES MUTES ==========

    public void addMute(Mute mute) throws SQLException {
        String sql = "INSERT INTO mutes (player_uuid, player_name, staff_uuid, staff_name, reason, mute_time, expiration_time, active) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, mute.getPlayerUuid().toString());
            stmt.setString(2, mute.getPlayerName());
            stmt.setString(3, mute.getStaffUuid() != null ? mute.getStaffUuid().toString() : null);
            stmt.setString(4, mute.getStaffName());
            stmt.setString(5, mute.getReason());
            stmt.setLong(6, mute.getMuteTime());
            stmt.setLong(7, mute.getExpirationTime());
            stmt.setBoolean(8, mute.isActive());
            stmt.executeUpdate();
        }
    }

    public Mute getActiveMute(UUID uuid) throws SQLException {
        if (!isAvailable()) return null;
        String sql = "SELECT * FROM mutes WHERE player_uuid = ? AND active = 1 ORDER BY mute_time DESC LIMIT 1";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return mapMute(rs);
            }
        }
        return null;
    }

    public List<Mute> getAllActiveMutes() throws SQLException {
        if (!isAvailable()) return new ArrayList<>();
        List<Mute> mutes = new ArrayList<>();
        String sql = "SELECT * FROM mutes WHERE active = 1";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql); ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) mutes.add(mapMute(rs));
        }
        return mutes;
    }

    public void removeMute(UUID uuid) throws SQLException {
        String sql = "UPDATE mutes SET active = 0 WHERE player_uuid = ? AND active = 1";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, uuid.toString());
            stmt.executeUpdate();
        }
    }

    // ========== GESTION DES REPORTS ==========

    public void addReport(Report report) throws SQLException {
        String sql = "INSERT INTO reports (reporter_uuid, reporter_name, reported_uuid, reported_name, reason, report_time, handled) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            stmt.setString(1, report.getReporterUuid().toString());
            stmt.setString(2, report.getReporterName());
            stmt.setString(3, report.getReportedUuid().toString());
            stmt.setString(4, report.getReportedName());
            stmt.setString(5, report.getReason());
            stmt.setLong(6, report.getReportTime());
            stmt.setBoolean(7, report.isHandled());
            stmt.executeUpdate();
            try (ResultSet rs = stmt.getGeneratedKeys()) {
                if (rs.next()) report.setId(rs.getInt(1));
            }
        }
    }

    public List<Report> getPendingReports() throws SQLException {
        if (!isAvailable()) return new ArrayList<>();
        List<Report> reports = new ArrayList<>();
        String sql = "SELECT * FROM reports WHERE handled = 0 ORDER BY report_time ASC";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql); ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) reports.add(mapReport(rs));
        }
        return reports;
    }

    public void markReportHandled(int reportId, UUID handlerUuid, String handlerName) throws SQLException {
        String sql = "UPDATE reports SET handled = 1, handler_uuid = ?, handler_name = ? WHERE id = ?";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, handlerUuid.toString());
            stmt.setString(2, handlerName);
            stmt.setInt(3, reportId);
            stmt.executeUpdate();
        }
    }

    // ========== GESTION DES IP BANS ==========

    public List<IPBan> getAllActiveIPBans() throws SQLException {
        if (!isAvailable()) return new ArrayList<>();
        List<IPBan> bans = new ArrayList<>();
        String sql = "SELECT * FROM ip_bans WHERE active = 1";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql); ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) bans.add(mapIPBan(rs));
        }
        return bans;
    }

    public void addIPBan(IPBan ban) throws SQLException {
        String sql = "INSERT INTO ip_bans (ip_address, staff_uuid, staff_name, reason, ban_time, expiration_time, active) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, ban.getIpAddress());
            stmt.setString(2, ban.getStaffUuid() != null ? ban.getStaffUuid().toString() : null);
            stmt.setString(3, ban.getStaffName());
            stmt.setString(4, ban.getReason());
            stmt.setLong(5, ban.getBanTime());
            stmt.setLong(6, ban.getExpirationTime());
            stmt.setBoolean(7, ban.isActive());
            stmt.executeUpdate();
        }
    }

    public void removeIPBan(String ip) throws SQLException {
        String sql = "UPDATE ip_bans SET active = 0 WHERE ip_address = ? AND active = 1";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, ip);
            stmt.executeUpdate();
        }
    }

    public IPBan getActiveIPBan(String ip) throws SQLException {
        if (!isAvailable()) return null;
        String sql = "SELECT * FROM ip_bans WHERE ip_address = ? AND active = 1 ORDER BY ban_time DESC LIMIT 1";
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, ip);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return mapIPBan(rs);
                }
            }
        }
        return null;
    }

    // ========== MAPPERS SQL -> JAVA ==========

    private Ban mapBan(ResultSet rs) throws SQLException {
        Ban ban = new Ban(UUID.fromString(rs.getString("player_uuid")), rs.getString("player_name"),
                rs.getString("staff_uuid") != null ? UUID.fromString(rs.getString("staff_uuid")) : null,
                rs.getString("staff_name"), rs.getString("reason"), rs.getLong("ban_time"), rs.getLong("expiration_time"));
        ban.setId(rs.getInt("id"));
        ban.setActive(rs.getBoolean("active"));
        ban.setServerName(rs.getString("server_name"));
        return ban;
    }

    private Mute mapMute(ResultSet rs) throws SQLException {
        Mute mute = new Mute(UUID.fromString(rs.getString("player_uuid")), rs.getString("player_name"),
                rs.getString("staff_uuid") != null ? UUID.fromString(rs.getString("staff_uuid")) : null,
                rs.getString("staff_name"), rs.getString("reason"), rs.getLong("mute_time"), rs.getLong("expiration_time"));
        mute.setId(rs.getInt("id"));
        mute.setActive(rs.getBoolean("active"));
        return mute;
    }

    private Report mapReport(ResultSet rs) throws SQLException {
        Report report = new Report(UUID.fromString(rs.getString("reporter_uuid")), rs.getString("reporter_name"),
                UUID.fromString(rs.getString("reported_uuid")), rs.getString("reported_name"),
                rs.getString("reason"), rs.getLong("report_time"));
        report.setId(rs.getInt("id"));
        report.setHandled(rs.getBoolean("handled"));
        String hUuid = rs.getString("handler_uuid");
        if (hUuid != null) report.setHandlerUuid(UUID.fromString(hUuid));
        report.setHandlerName(rs.getString("handler_name"));
        return report;
    }

    private IPBan mapIPBan(ResultSet rs) throws SQLException {
        IPBan ban = new IPBan(rs.getString("ip_address"),
                rs.getString("staff_uuid") != null ? UUID.fromString(rs.getString("staff_uuid")) : null,
                rs.getString("staff_name"), rs.getString("reason"), rs.getLong("ban_time"), rs.getLong("expiration_time"));
        ban.setId(rs.getInt("id"));
        ban.setActive(rs.getBoolean("active"));
        return ban;
    }
}