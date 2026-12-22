package ru.minepolis.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import ru.minepolis.common.EconomyMessage;

import java.util.*;

/** Pan/zoom metro canvas. Shared station IDs form real interchange nodes between lines. */
final class MetroMapRenderer {
    private static final int BACKGROUND = 0xFF07090D;
    private static final int GRID = 0xFF151A22;
    private static final int LABEL = 0xFFF2F4F7;
    private static final int TRACK_WIDTH = 4;

    private MetroMapRenderer() { }

    static void render(GuiGraphics g, Font font,
                       List<EconomyMessage.MetroLineEntry> lines,
                       List<EconomyMessage.MetroStationEntry> stations,
                       int left, int top, int right, int bottom,
                       int panX, int panY, float zoom) {
        if (right <= left || bottom <= top) return;
        g.fill(left, top, right, bottom, BACKGROUND);
        g.fill(left, top, right, top + 1, 0xFF555B65);
        g.fill(left, bottom - 1, right, bottom, 0xFF555B65);
        g.fill(left, top, left + 1, bottom, 0xFF555B65);
        g.fill(right - 1, top, right, bottom, 0xFF555B65);

        // Clip every map primitive, including labels, circles, the central hub and future stations.
        // Clipping the whole viewport is safer than relying on each renderer to clamp its own geometry.
        g.enableScissor(left + 1, top + 1, right - 1, bottom - 1);
        try {
        float unit = Math.min((right - left - 36) / 1000.0F, (bottom - top - 36) / 600.0F) * zoom;
        float cx = (left + right) / 2.0F + panX;
        float cy = (top + bottom) / 2.0F + panY;
        // A quiet coordinate grid makes large maps easier to navigate without turning the canvas into a panel of tiles.
        for (int i = -10; i <= 10; i++) {
            int gx = Math.round(cx + i * 50 * unit);
            int gy = Math.round(cy + i * 50 * unit);
            if (gx > left && gx < right) g.fill(gx, top + 1, gx + 1, bottom - 1, GRID);
            if (gy > top && gy < bottom) g.fill(left + 1, gy, right - 1, gy + 1, GRID);
        }

        Map<String, Integer> stationLineCounts = new HashMap<>();
        Map<String, EconomyMessage.MetroStationEntry> uniqueStations = new LinkedHashMap<>();
        for (EconomyMessage.MetroStationEntry station : stations) {
            stationLineCounts.merge(station.id(), 1, Integer::sum);
            uniqueStations.putIfAbsent(station.id(), station);
        }

        for (EconomyMessage.MetroLineEntry line : lines) {
            List<EconomyMessage.MetroStationEntry> route = stations.stream()
                    .filter(station -> station.lineId().equals(line.id()))
                    .sorted(Comparator.comparingInt(EconomyMessage.MetroStationEntry::position))
                    .toList();
            int color = 0xFF000000 | line.color();
            if (route.isEmpty()) {
                // A newly created line is visible immediately, even before its first station is placed.
                if ("VERTICAL".equals(line.orientation()))
                    segment(g, cx, top - 300, cx, bottom + 300, color, left, top, right, bottom);
                else
                    segment(g, left - 300, cy, right + 300, cy, color, left, top, right, bottom);
            } else if (route.size() == 1) {
                EconomyMessage.MetroStationEntry station = route.get(0);
                float sx = mapX(station.x(), cx, unit);
                float sy = mapY(station.y(), cy, unit);
                if ("VERTICAL".equals(line.orientation()))
                    segment(g, sx, top - 300, sx, bottom + 300, color, left, top, right, bottom);
                else
                    segment(g, left - 300, sy, right + 300, sy, color, left, top, right, bottom);
            } else {
                for (int i = 1; i < route.size(); i++) {
                    EconomyMessage.MetroStationEntry a = route.get(i - 1);
                    EconomyMessage.MetroStationEntry b = route.get(i);
                    float ax = mapX(a.x(), cx, unit), ay = mapY(a.y(), cy, unit);
                    float bx = mapX(b.x(), cx, unit), by = mapY(b.y(), cy, unit);
                    if ("VERTICAL".equals(line.orientation())) {
                        segment(g, ax, ay, ax, by, color, left, top, right, bottom);
                        segment(g, ax, by, bx, by, color, left, top, right, bottom);
                    } else {
                        segment(g, ax, ay, bx, ay, color, left, top, right, bottom);
                        segment(g, bx, ay, bx, by, color, left, top, right, bottom);
                    }
                }
            }
        }

        for (EconomyMessage.MetroStationEntry station : uniqueStations.values()) {
            if ("center".equals(station.id())) continue;
            float sx = mapX(station.x(), cx, unit);
            float sy = mapY(station.y(), cy, unit);
            if (sx < left - 20 || sx > right + 20 || sy < top - 20 || sy > bottom + 20) continue;
            int color = 0xFF000000 | lines.stream()
                    .filter(line -> stations.stream().anyMatch(s -> s.id().equals(station.id()) && s.lineId().equals(line.id())))
                    .mapToInt(EconomyMessage.MetroLineEntry::color).findFirst().orElse(0xFFFFFF);
            int radius = stationLineCounts.getOrDefault(station.id(), 0) > 1 ? 7 : 6;
            circle(g, Math.round(sx), Math.round(sy), radius, 0xFFFFFFFF);
            circle(g, Math.round(sx), Math.round(sy), radius - 2, color);
            circle(g, Math.round(sx), Math.round(sy), 2, 0xFFFFFFFF);
            int labelX = Math.min(Math.max(left + 6, Math.round(sx) + 10), right - font.width(station.name()) - 6);
            int labelY = Math.max(top + 5, Math.min(bottom - 12, Math.round(sy) - 5));
            g.drawString(font, station.name(), labelX, labelY, LABEL, true);
        }

        // Permanent interchange hub: always exactly at the map origin (500, 300).
        int centerX = Math.round(cx);
        int centerY = Math.round(cy);
        circle(g, centerX, centerY, 16, 0xFFFFFFFF);
        circle(g, centerX, centerY, 13, 0xFF090D14);
        circle(g, centerX, centerY, 9, 0xFFFFD166);
        circle(g, centerX, centerY, 5, 0xFFFFFFFF);
        circle(g, centerX, centerY, 2, 0xFF090D14);
        String centerLabel = "ЦЕНТР";
        g.drawString(font, centerLabel, centerX - font.width(centerLabel) / 2, centerY + 19, 0xFFFFD166, true);
        } finally {
            g.disableScissor();
        }
    }

    private static float mapX(int x, float center, float unit) { return center + (x - 500) * unit; }
    private static float mapY(int y, float center, float unit) { return center + (y - 300) * unit; }

    private static void segment(GuiGraphics g, float x1, float y1, float x2, float y2, int color,
                                int left, int top, int right, int bottom) {
        int ax = Math.round(x1), ay = Math.round(y1), bx = Math.round(x2), by = Math.round(y2);
        if (ay == by) {
            int l = Math.max(left + 1, Math.min(ax, bx));
            int r = Math.min(right - 1, Math.max(ax, bx) + 1);
            if (r > l && ay >= top && ay < bottom) g.fill(l, ay - TRACK_WIDTH / 2, r, ay + TRACK_WIDTH / 2 + 1, color);
        } else if (ax == bx) {
            int t = Math.max(top + 1, Math.min(ay, by));
            int b = Math.min(bottom - 1, Math.max(ay, by) + 1);
            if (b > t && ax >= left && ax < right) g.fill(ax - TRACK_WIDTH / 2, t, ax + TRACK_WIDTH / 2 + 1, b, color);
        }
    }

    private static void circle(GuiGraphics g, int cx, int cy, int radius, int color) {
        for (int y = -radius; y <= radius; y++) {
            int half = (int) Math.floor(Math.sqrt(radius * radius - y * y));
            g.fill(cx - half, cy + y, cx + half + 1, cy + y + 1, color);
        }
    }
}
