package ru.minepolis.economy;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseSettingsTest {

    @Test
    void loadsValidDatabaseSettingsAndBuildsJdbcUrl() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("database.host", "db.example.com");
        config.set("database.port", 3307);
        config.set("database.name", "minepolis_test");
        config.set("database.username", "economy");
        config.set("database.password", "secret");
        config.set("database.maximum-pool-size", 12);
        config.set("database.connection-timeout", 5000);
        config.set("database.use-ssl", true);
        config.set("database.allow-public-key-retrieval", false);

        DatabaseSettings settings = DatabaseSettings.load(config);

        assertEquals("db.example.com", settings.host());
        assertEquals(3307, settings.port());
        assertEquals("minepolis_test", settings.database());
        assertEquals(12, settings.maximumPoolSize());
        assertEquals(5000L, settings.connectionTimeoutMillis());
        assertEquals(
                "jdbc:mysql://db.example.com:3307/minepolis_test?useSSL=true&allowPublicKeyRetrieval=false&serverTimezone=UTC",
                settings.jdbcUrl()
        );
    }

    @Test
    void usesSafeDefaultsForOptionalConnectionOptions() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("database.username", "minepolis");

        DatabaseSettings settings = DatabaseSettings.load(config);

        assertEquals("127.0.0.1", settings.host());
        assertEquals(3306, settings.port());
        assertEquals(10, settings.maximumPoolSize());
        assertFalse(settings.useSsl());
        assertTrue(settings.allowPublicKeyRetrieval());
    }

    @Test
    void rejectsInvalidHost() {
        YamlConfiguration config = validConfig();
        config.set("database.host", " ");

        assertThrows(IllegalArgumentException.class, () -> DatabaseSettings.load(config));
    }

    @Test
    void rejectsInvalidPort() {
        YamlConfiguration config = validConfig();
        config.set("database.port", 70000);

        assertThrows(IllegalArgumentException.class, () -> DatabaseSettings.load(config));
    }

    @Test
    void rejectsUnsafeDatabaseName() {
        YamlConfiguration config = validConfig();
        config.set("database.name", "minepolis; DROP TABLE accounts");

        assertThrows(IllegalArgumentException.class, () -> DatabaseSettings.load(config));
    }

    @Test
    void rejectsEmptyUsername() {
        YamlConfiguration config = validConfig();
        config.set("database.username", " ");

        assertThrows(IllegalArgumentException.class, () -> DatabaseSettings.load(config));
    }

    @Test
    void rejectsOutOfRangePoolSizeAndTimeout() {
        YamlConfiguration config = validConfig();
        config.set("database.maximum-pool-size", 0);
        assertThrows(IllegalArgumentException.class, () -> DatabaseSettings.load(config));

        config.set("database.maximum-pool-size", 10);
        config.set("database.connection-timeout", 100);
        assertThrows(IllegalArgumentException.class, () -> DatabaseSettings.load(config));
    }

    private static YamlConfiguration validConfig() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("database.host", "127.0.0.1");
        config.set("database.port", 3306);
        config.set("database.name", "minepolis");
        config.set("database.username", "minepolis");
        config.set("database.password", "password");
        return config;
    }
}
