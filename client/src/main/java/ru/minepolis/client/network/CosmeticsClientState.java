package ru.minepolis.client.network;

import ru.minepolis.common.EconomyMessage;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Client-side snapshot of the server-authoritative cosmetics collection. */
public final class CosmeticsClientState {
    private static List<EconomyMessage.CosmeticEntry> entries = List.of();
    private static String lastStatus;
    private static boolean loading;
    private static volatile boolean visible = true;
    private static final Map<UUID, String> EQUIPPED_BY_PLAYER = new ConcurrentHashMap<>();

    private CosmeticsClientState() { }

    public static void setLoading() { loading = true; lastStatus = null; }
    public static void setEntries(List<EconomyMessage.CosmeticEntry> value) {
        entries = List.copyOf(value);
        loading = false;
    }
    public static void setStatus(String status) { lastStatus = status; loading = false; }
    public static List<EconomyMessage.CosmeticEntry> entries() { return entries; }
    public static String lastStatus() { return lastStatus; }
    public static boolean loading() { return loading; }
    public static boolean visible() { return visible; }
    public static boolean toggleVisibility() { visible = !visible; return visible; }
    public static boolean isOwned(String id) {
        return entries.stream().anyMatch(entry -> entry.accessoryId().equals(id) && entry.owned());
    }
    public static boolean isEquipped(String id) {
        return entries.stream().anyMatch(entry -> entry.accessoryId().equals(id) && entry.equipped());
    }
    public static void setPlayerAccessory(UUID playerId, String accessoryId) {
        if (accessoryId == null) EQUIPPED_BY_PLAYER.remove(playerId);
        else EQUIPPED_BY_PLAYER.put(playerId, accessoryId);
    }
    public static String equippedFor(UUID playerId) { return EQUIPPED_BY_PLAYER.get(playerId); }
    public static void reset() {
        entries = List.of(); lastStatus = null; loading = false; EQUIPPED_BY_PLAYER.clear();
    }
}
