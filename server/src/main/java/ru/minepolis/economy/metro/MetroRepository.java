package ru.minepolis.economy.metro;

import ru.minepolis.common.EconomyMessage;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;

/** MySQL-backed metro map. Every JDBC operation is executed away from the Paper thread. */
public final class MetroRepository {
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
            } catch (Exception e) { throw new IllegalStateException("Could not initialize metro schema.", e); }
        }, executor);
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
                ps -> { ps.setInt(1,x); ps.setInt(2,y); ps.setString(3,id); });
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
