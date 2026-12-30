package civitas.service;

import civitas.engine.Simulation;
import civitas.engine.SimulationEngine;
import civitas.model.Scenario;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.*;
import java.sql.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class SaveService {
    private final ObjectMapper json = new ObjectMapper();
    private final Path directory;
    private final String url;
    private final String user;
    private final String password;
    private final String database;
    private boolean initialized;

    public SaveService(Path directory) {
        this(directory, System.getenv().getOrDefault("CIVITAS_MYSQL_HOST", "127.0.0.1"),
                System.getenv().getOrDefault("CIVITAS_MYSQL_PORT", "3306"),
                System.getenv().getOrDefault("CIVITAS_MYSQL_USER", "root"),
                System.getenv().getOrDefault("CIVITAS_MYSQL_PASSWORD", ""), "civitas");
    }

    public SaveService(Path directory, String host, String port, String user, String password, String database) {
        if (!host.matches("[a-zA-Z0-9._-]+") || !port.matches("[0-9]{1,5}")
                || Integer.parseInt(port) < 1 || Integer.parseInt(port) > 65535
                || user.isBlank() || !database.matches("[a-zA-Z0-9_]{1,64}")) {
            throw new IllegalArgumentException("请检查 MySQL 主机、端口、用户名和数据库名");
        }
        this.directory = directory.toAbsolutePath().normalize();
        this.user = user;
        this.password = password;
        this.database = database;
        url = "jdbc:mysql://" + host + ":" + port + "/?connectTimeout=4000&socketTimeout=10000"
                + "&sslMode=REQUIRED&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true";
    }

    private record Save(int version, long seed, List<Simulation.Action> actions, Scenario scenario,
                        String name) {}

    public record SaveInfo(UUID id, String name, Scenario scenario, int completedQuarters,
                           Instant modified, String error) {}

    private Connection connect() throws SQLException, IOException {
        Files.createDirectories(directory);
        Connection connection = DriverManager.getConnection(url, user, password);
        try {
            if (!initialized) {
                try (var statement = connection.createStatement()) {
                    statement.execute("CREATE DATABASE IF NOT EXISTS `" + database + "` CHARACTER SET utf8mb4");
                }
            }
            connection.setCatalog(database);
            if (!initialized) {
                initialize(connection);
                initialized = true;
            }
            return connection;
        } catch (SQLException | IOException ex) {
            connection.close();
            throw ex;
        }
    }

    private void initialize(Connection connection) throws SQLException, IOException {
        try (var statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS game_saves (
                        id CHAR(36) PRIMARY KEY, save_name VARCHAR(40) NOT NULL,
                        scenario VARCHAR(24) NOT NULL, completed_quarters INT NOT NULL,
                        catalog_version INT NOT NULL, seed BIGINT NOT NULL,
                        actions JSON NOT NULL, modified_at TIMESTAMP(6) NOT NULL
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                    """);
            // 导入记录独立于存档，删除后重启也不会重新导入。
            statement.execute("CREATE TABLE IF NOT EXISTS imported_files (filename VARCHAR(512) PRIMARY KEY)"
                    + " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_bin");
        }
        connection.setAutoCommit(false);
        try (var files = Files.newDirectoryStream(directory, "*.json");
             var exists = connection.prepareStatement("SELECT filename FROM imported_files WHERE filename = ?");
             var mark = connection.prepareStatement("INSERT INTO imported_files (filename) VALUES (?)")) {
            for (Path file : files) {
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                    continue;
                }
                String filename = file.getFileName().toString();
                exists.setString(1, filename);
                try (var result = exists.executeQuery()) {
                    if (result.next()) continue;
                }
                Save old;
                try {
                    old = json.readValue(file.toFile(), Save.class);
                    validate(old);
                } catch (IOException ex) {
                    // 损坏的旧文件不阻塞其他存档，修复后可在下次启动时导入。
                    continue;
                }
                insert(connection, old, Files.getLastModifiedTime(file).toInstant());
                mark.setString(1, filename);
                mark.executeUpdate();
            }
            connection.commit();
        } catch (SQLException | IOException ex) {
            connection.rollback();
            throw ex;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    public UUID save(Simulation simulation) throws IOException {
        return save(simulation, simulation.scenario().name + " Q" + simulation.current().quarter());
    }

    public UUID save(Simulation simulation, String name) throws IOException {
        var save = new Save(simulation.catalogVersion(), simulation.seed(), simulation.actions(),
                simulation.scenario(), validName(name));
        try (var connection = connect()) {
            return insert(connection, save, Instant.now());
        } catch (SQLException ex) {
            throw databaseError(ex);
        }
    }

    private UUID insert(Connection connection, Save save, Instant modified) throws SQLException, IOException {
        UUID id = UUID.randomUUID();
        Scenario country = save.version() == 1 ? Scenario.BAY : save.scenario();
        int quarters = (int) save.actions().stream().filter(a -> "END".equals(a.id())).count();
        String name = save.name() == null ? country.name + " Q" + quarters : save.name();
        try (var sql = connection.prepareStatement("""
                INSERT INTO game_saves (id, save_name, scenario, completed_quarters,
                    catalog_version, seed, actions, modified_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """)) {
            sql.setString(1, id.toString());
            sql.setString(2, name);
            sql.setString(3, country.name());
            sql.setInt(4, quarters);
            sql.setInt(5, save.version());
            sql.setLong(6, save.seed());
            sql.setString(7, json.writeValueAsString(save.actions()));
            sql.setTimestamp(8, Timestamp.from(modified));
            sql.executeUpdate();
        }
        return id;
    }

    private String validName(String name) throws IOException {
        if (name == null || name.isBlank() || name.strip().length() > 40
                || name.chars().anyMatch(Character::isISOControl)) {
            throw new IOException("请输入 1 至 40 个字符的存档名称");
        }
        return name.strip();
    }

    public List<SaveInfo> list() throws IOException {
        var result = new ArrayList<SaveInfo>();
        try (var connection = connect();
             var sql = connection.prepareStatement("""
                     SELECT id, save_name, scenario, completed_quarters, modified_at, catalog_version
                     FROM game_saves ORDER BY modified_at DESC, id
                     """);
             var rows = sql.executeQuery()) {
            while (rows.next()) {
                int version = rows.getInt("catalog_version");
                String error = version < 1 || version > CatalogLoader.CURRENT_VERSION
                        ? "不支持的存档版本" : null;
                result.add(new SaveInfo(UUID.fromString(rows.getString("id")), rows.getString("save_name"),
                        Scenario.valueOf(rows.getString("scenario")), rows.getInt("completed_quarters"),
                        rows.getTimestamp("modified_at").toInstant(), error));
            }
            return List.copyOf(result);
        } catch (SQLException ex) {
            throw databaseError(ex);
        }
    }

    public void rename(UUID id, String name) throws IOException {
        String cleaned = validName(name);
        try (var connection = connect();
             var sql = connection.prepareStatement("""
                     UPDATE game_saves SET save_name = ?, modified_at = CURRENT_TIMESTAMP(6) WHERE id = ?
                     """)) {
            sql.setString(1, cleaned);
            sql.setString(2, id.toString());
            requireSaved(sql.executeUpdate());
        } catch (SQLException ex) {
            throw databaseError(ex);
        }
    }

    public void delete(UUID id) throws IOException {
        try (var connection = connect();
             var sql = connection.prepareStatement("DELETE FROM game_saves WHERE id = ?")) {
            sql.setString(1, id.toString());
            requireSaved(sql.executeUpdate());
        } catch (SQLException ex) {
            throw databaseError(ex);
        }
    }

    private void requireSaved(int count) throws IOException {
        if (count != 1) throw new IOException("存档不存在，请刷新列表");
    }

    private IOException databaseError(SQLException ex) {
        String message = switch (ex.getErrorCode()) {
            case 1045 -> "用户名或密码错误";
            case 1044, 1142 -> "账号缺少建库、建表或存档操作权限";
            default -> "请检查服务、连接设置及数据库权限";
        };
        return new IOException("MySQL 连接或操作失败，" + message + "（错误码 " + ex.getErrorCode() + "）", ex);
    }

    private void validate(Save save) throws IOException {
        if (save == null || save.actions() == null || save.version() < 1
                || save.version() > CatalogLoader.CURRENT_VERSION
                || (save.version() > 1 && save.scenario() == null)
                || save.actions().stream().anyMatch(a -> a == null || a.id() == null)) {
            throw new IOException("存档版本不匹配或内容缺失");
        }
        if (save.name() != null) validName(save.name());
    }

    public Simulation load(UUID id) throws IOException {
        Save save;
        try (var connection = connect();
             var sql = connection.prepareStatement("""
                     SELECT catalog_version, seed, actions, scenario, save_name FROM game_saves WHERE id = ?
                     """)) {
            sql.setString(1, id.toString());
            try (var rows = sql.executeQuery()) {
                if (!rows.next()) throw new IOException("存档不存在，请刷新列表");
                var actions = json.readValue(rows.getString("actions"), Simulation.Action[].class);
                save = new Save(rows.getInt("catalog_version"), rows.getLong("seed"),
                        actions == null ? null : java.util.Arrays.asList(actions),
                        Scenario.valueOf(rows.getString("scenario")), rows.getString("save_name"));
            }
        } catch (SQLException ex) {
            throw databaseError(ex);
        }
        validate(save);
        try {
            Simulation engine = new SimulationEngine(save.seed(), save.scenario(), save.version());
            for (var action : save.actions()) {
                if (action.id().equals("END")) {
                    engine.endQuarter();
                } else if (action.optionId() == null) {
                    engine.adopt(action.id());
                } else {
                    engine.choose(action.id(), action.optionId());
                }
            }
            return engine;
        } catch (RuntimeException ex) {
            throw new IOException("存档中的决策记录无效", ex);
        }
    }
}
