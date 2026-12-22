package ru.minepolis.economy.metro;

import ru.minepolis.common.EconomyMessage;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;

/** MySQL-backed metro map. Every JDBC operation is executed away from the Paper thread. */
public final class MetroRepository {
    public static final String HORIZONTAL_MAIN = "main_horizontal";
    public static final String VERTICAL_MAIN = "main_vertical";
    public static final String CENTER_STATION = "center";
    private static final int CENTER_X = 500;
    private static final int CENTER_Y = 300;
    private static final int BRANCH_LENGTH = 180;

    private final DataSource dataSource;
    private final Executor executor;

    public MetroRepository(DataSource dataSource, Executor executor) {
        this.dataSource = Objects.requireNonNull(dataSource);
        this.executor = Objects.requireNonNull(executor);
    }

    public CompletionStage<Void> initializeSchema() {
        return CompletableFuture.runAsync(() -> {
            try (Connection c = dataSource.getConnection(); Statement s = c.createStatement()) {
                s.execute("""
                    CREATE TABLE IF NOT EXISTS minepolis_metro_lines (
                      line_id VARCHAR(32) NOT NULL,
                      name VARCHAR(48) NOT NULL,
                      color INT NOT NULL,
                      orientation VARCHAR(16) NOT NULL DEFAULT 'HORIZONTAL',
                      created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                      PRIMARY KEY (line_id)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                    """);
                try (ResultSet columns = c.getMetaData().getColumns(c.getCatalog(), null,
                        "minepolis_metro_lines", "orientation")) {
                    if (!columns.next()) {
                        try (Statement alter = c.createStatement()) {
                            alter.execute("ALTER TABLE minepolis_metro_lines ADD COLUMN orientation VARCHAR(16) NOT NULL DEFAULT 'HORIZONTAL'");
                        }
                    }
                }
                s.execute("""
                    CREATE TABLE IF NOT EXISTS minepolis_metro_stations (
                      line_id VARCHAR(32) NOT NULL,
                      station_id VARCHAR(32) NOT NULL,
                      name VARCHAR(48) NOT NULL,
                      map_x SMALLINT UNSIGNED NOT NULL,
                      map_y SMALLINT UNSIGNED NOT NULL,
                      position_index SMALLINT UNSIGNED NOT NULL DEFAULT 0,
                      PRIMARY KEY (line_id, station_id),
                      INDEX idx_metro_station_position (line_id, position_index),
                      CONSTRAINT fk_metro_station_line FOREIGN KEY (line_id)
                        REFERENCES minepolis_metro_lines(line_id) ON DELETE CASCADE
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                    """);
                seedDefaultLine(c, HORIZONTAL_MAIN, "Главная — горизонтальная", 0x9E9E9E, "HORIZONTAL");
                seedDefaultLine(c, VERTICAL_MAIN, "Главная — вертикальная", 0x9E9E9E, "VERTICAL");
                seedCenter(c, HORIZONTAL_MAIN);
                seedCenter(c, VERTICAL_MAIN);
            } catch (Exception e) { throw new IllegalStateException("Could not initialize metro schema.", e); }
        }, executor);
    }

    private static void seedDefaultLine(Connection c, String id, String name, int color, String orientation) throws Exception {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO minepolis_metro_lines(line_id,name,color,orientation) VALUES(?,?,?,?) " +
                "ON DUPLICATE KEY UPDATE name=VALUES(name),color=VALUES(color),orientation=VALUES(orientation)")) {
            ps.setString(1, id); ps.setString(2, name); ps.setInt(3, color); ps.setString(4, orientation);
            ps.executeUpdate();
        }
    }

    private static void seedCenter(Connection c, String lineId) throws Exception {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT IGNORE INTO minepolis_metro_stations(line_id,station_id,name,map_x,map_y,position_index)
                VALUES(?,?,?,?,?,0)
                """)) {
            ps.setString(1, lineId); ps.setString(2, CENTER_STATION); ps.setString(3, "Центр");
            ps.setInt(4, CENTER_X); ps.setInt(5, CENTER_Y); ps.executeUpdate();
        }
    }

    public CompletionStage<Snapshot> load() {
        return CompletableFuture.supplyAsync(() -> {
            List<EconomyMessage.MetroLineEntry> lines = new ArrayList<>();
            List<EconomyMessage.MetroStationEntry> stations = new ArrayList<>();
            try (Connection c = dataSource.getConnection()) {
                try (PreparedStatement lp = c.prepareStatement(
                        "SELECT line_id,name,color,orientation FROM minepolis_metro_lines ORDER BY line_id");
                     ResultSet lr = lp.executeQuery()) {
                    while (lr.next()) {
                        if (lines.size() >= 32) break;
                        lines.add(new EconomyMessage.MetroLineEntry(lr.getString(1), lr.getString(2), lr.getInt(3), lr.getString(4)));
                    }
                }
                try (PreparedStatement sp = c.prepareStatement("""
                        SELECT s.line_id,s.station_id,s.name,s.map_x,s.map_y,s.position_index
                        FROM minepolis_metro_stations s
                        INNER JOIN minepolis_metro_lines l ON l.line_id=s.line_id
                        ORDER BY s.line_id,s.position_index,s.station_id
                        LIMIT 257
                        """); ResultSet sr = sp.executeQuery()) {
                    while (sr.next()) {
                        if (stations.size() >= 256) break;
                        stations.add(new EconomyMessage.MetroStationEntry(sr.getString(1), sr.getString(2),
                                sr.getString(3), sr.getInt(4), sr.getInt(5), sr.getInt(6)));
                    }
                }
            } catch (Exception e) { throw new IllegalStateException("Could not load metro scheme.", e); }
            return new Snapshot(List.copyOf(lines), List.copyOf(stations));
        }, executor);
    }

    public CompletionStage<Void> addLine(String id, String name, int color, String orientation) {
        return execute("INSERT INTO minepolis_metro_lines(line_id,name,color,orientation) VALUES(?,?,?,?)",
                ps -> { ps.setString(1,id); ps.setString(2,name); ps.setInt(3,color); ps.setString(4,orientation); });
    }

    /** Creates a branch and its anchor/terminal stations in one transaction. */
    public CompletionStage<Void> addBranch(String id, int color, String parentLine, String anchorId,
                                           String direction, String name) {
        return CompletableFuture.runAsync(() -> {
            try (Connection c = dataSource.getConnection()) {
                c.setAutoCommit(false);
                try {
                    int x, y;
                    String anchorName;
                    String parentOrientation;
                    try (PreparedStatement find = c.prepareStatement("""
                            SELECT s.map_x,s.map_y,s.name,l.orientation
                            FROM minepolis_metro_stations s
                            INNER JOIN minepolis_metro_lines l ON l.line_id=s.line_id
                            WHERE s.line_id=? AND s.station_id=?
                            """)) {
                        find.setString(1, parentLine);
                        find.setString(2, anchorId);
                        try (ResultSet rs = find.executeQuery()) {
                            if (!rs.next()) throw new IllegalArgumentException(
                                    "Станция «" + anchorId + "» не найдена на линии " + parentLine + ".");
                            x = rs.getInt(1); y = rs.getInt(2); anchorName = rs.getString(3);
                            parentOrientation = rs.getString(4);
                        }
                    }
                    boolean horizontalParent = "HORIZONTAL".equalsIgnoreCase(parentOrientation);
                    boolean perpendicular = horizontalParent
                            ? (direction.equals("UP") || direction.equals("DOWN"))
                            : (direction.equals("LEFT") || direction.equals("RIGHT"));
                    if (!perpendicular) throw new IllegalArgumentException(
                            horizontalParent
                                    ? "От горизонтальной линии ответвление создаётся только вверх или вниз."
                                    : "От вертикальной линии ответвление создаётся только влево или вправо.");
                    String orientation = (direction.equals("LEFT") || direction.equals("RIGHT")) ? "HORIZONTAL" : "VERTICAL";
                    int endX = x, endY = y;
                    switch (direction) {
                        case "LEFT" -> endX = Math.max(0, x - BRANCH_LENGTH);
                        case "RIGHT" -> endX = Math.min(1000, x + BRANCH_LENGTH);
                        case "UP" -> endY = Math.max(0, y - BRANCH_LENGTH);
                        case "DOWN" -> endY = Math.min(600, y + BRANCH_LENGTH);
                        default -> throw new IllegalArgumentException("Направление: left, right, up или down.");
                    }
                    try (PreparedStatement line = c.prepareStatement(
                            "INSERT INTO minepolis_metro_lines(line_id,name,color,orientation) VALUES(?,?,?,?)")) {
                        line.setString(1,id); line.setString(2,name); line.setInt(3,color); line.setString(4,orientation);
                        line.executeUpdate();
                    }
                    try (PreparedStatement station = c.prepareStatement("""
                            INSERT INTO minepolis_metro_stations(line_id,station_id,name,map_x,map_y,position_index)
                            VALUES(?,?,?,?,?,?)
                            """)) {
                        station.setString(1,id); station.setString(2,anchorId); station.setString(3,anchorName);
                        station.setInt(4,x); station.setInt(5,y); station.setInt(6,0); station.executeUpdate();
                        station.setString(1,id); station.setString(2,id + "_end"); station.setString(3,name);
                        station.setInt(4,endX); station.setInt(5,endY); station.setInt(6,1); station.executeUpdate();
                    }
                    c.commit();
                } catch (Exception e) {
                    c.rollback();
                    throw e;
                } finally {
                    c.setAutoCommit(true);
                }
            } catch (Exception e) {
                if (e instanceof IllegalArgumentException iae) throw iae;
                throw new IllegalStateException("Metro branch creation failed.", e);
            }
        }, executor);
    }

    public CompletionStage<Void> updateLineOrientation(String id, String orientation) {
        return execute("UPDATE minepolis_metro_lines SET orientation=? WHERE line_id=?",
                ps -> { ps.setString(1, orientation); ps.setString(2, id); });
    }

    public CompletionStage<Void> removeLine(String id) {
        return execute("DELETE FROM minepolis_metro_lines WHERE line_id=?", ps -> ps.setString(1,id));
    }

    public CompletionStage<Void> addStation(String lineId, String id, String name, int x, int y, int position) {
        return execute("""
                INSERT INTO minepolis_metro_stations(line_id,station_id,name,map_x,map_y,position_index)
                VALUES(?,?,?,?,?,?)
                ON DUPLICATE KEY UPDATE name=VALUES(name),map_x=VALUES(map_x),map_y=VALUES(map_y),position_index=VALUES(position_index)
                """, ps -> {
            ps.setString(1,lineId); ps.setString(2,id); ps.setString(3,name);
            ps.setInt(4,x); ps.setInt(5,y); ps.setInt(6,position);
        });
    }

    public CompletionStage<Void> removeStation(String id) {
        return execute("DELETE FROM minepolis_metro_stations WHERE station_id=?", ps -> ps.setString(1,id));
    }

    public CompletionStage<Void> renameStation(String id, String name) {
        return execute("UPDATE minepolis_metro_stations SET name=? WHERE station_id=?",
                ps -> { ps.setString(1,name); ps.setString(2,id); });
    }

    public CompletionStage<Void> moveStation(String id, int x, int y) {
        return execute("UPDATE minepolis_metro_stations SET map_x=?,map_y=? WHERE station_id=?",
                ps -> { ps.setInt(1,x); ps.setInt(2,y); });
    }

    private CompletionStage<Void> execute(String sql, Binder binder) {
        return CompletableFuture.runAsync(() -> {
            try (Connection c = dataSource.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
                binder.bind(ps);
                ps.executeUpdate();
            } catch (Exception e) { throw new IllegalStateException("Metro database operation failed.", e); }
        }, executor);
    }

    @FunctionalInterface private interface Binder { void bind(PreparedStatement statement) throws Exception; }
    public record Snapshot(List<EconomyMessage.MetroLineEntry> lines,
                           List<EconomyMessage.MetroStationEntry> stations) { }
}
