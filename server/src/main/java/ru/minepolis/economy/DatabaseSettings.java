package ru.minepolis.economy;

import org.bukkit.configuration.file.FileConfiguration;

/**
 * Immutable, validated MySQL connection settings.
 */
public record DatabaseSettings(
        String host,
        int port,
        String database,
        String username,
        String password,
        int maximumPoolSize,
        long connectionTimeoutMillis,
        boolean useSsl,
        boolean allowPublicKeyRetrieval
) {
    public static DatabaseSettings load(MinePolisEconomy plugin) {
        FileConfiguration config = plugin.getConfig();

        String host = config.getString("database.host", "127.0.0.1");
        int port = config.getInt("database.port", 3306);
        String database = config.getString("database.name", "minepolis");
        String username = config.getString("database.username", "minepolis");
        String password = config.getString("database.password", "");
        int maximumPoolSize = config.getInt("database.maximum-pool-size", 10);
        long connectionTimeoutMillis = config.getLong("database.connection-timeout", 10000L);
        boolean useSsl = config.getBoolean("database.use-ssl", false);
        boolean allowPublicKeyRetrieval = config.getBoolean(
                "database.allow-public-key-retrieval", true);

        if (host == null || host.isBlank() || host.contains("/") || host.contains(" ")) {
            throw new IllegalArgumentException("'database.host' must be a valid hostname or IP address.");
        }
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("'database.port' must be between 1 and 65535.");
        }
        if (database == null || !database.matches("[A-Za-z0-9_]+")) {
            throw new IllegalArgumentException(
                    "'database.name' may contain only Latin letters, digits and underscores.");
        }
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("'database.username' must not be empty.");
        }
        if (password == null) {
            throw new IllegalArgumentException("'database.password' must not be null.");
        }
        if (maximumPoolSize < 1 || maximumPoolSize > 32) {
            throw new IllegalArgumentException("'database.maximum-pool-size' must be between 1 and 32.");
        }
        if (connectionTimeoutMillis < 250 || connectionTimeoutMillis > 30000) {
            throw new IllegalArgumentException(
                    "'database.connection-timeout' must be between 250 and 30000 milliseconds.");
        }

        return new DatabaseSettings(
                host.trim(),
                port,
                database,
                username.trim(),
                password,
                maximumPoolSize,
                connectionTimeoutMillis,
                useSsl,
                allowPublicKeyRetrieval
        );
    }

    public String jdbcUrl() {
        return "jdbc:mysql://" + host + ":" + port + "/" + database
                + "?useSSL=" + useSsl
                + "&allowPublicKeyRetrieval=" + allowPublicKeyRetrieval
                + "&serverTimezone=UTC";
    }
}
