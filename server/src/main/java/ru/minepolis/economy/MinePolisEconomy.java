package ru.minepolis.economy;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import ru.minepolis.common.EconomyProtocol;
import ru.minepolis.economy.account.AccountService;
import ru.minepolis.economy.command.EconomyCommand;
import ru.minepolis.economy.cosmetics.MySqlCosmeticsRepository;
import ru.minepolis.economy.account.MySqlAccountRepository;
import ru.minepolis.economy.listener.PlayerJoinListener;
import ru.minepolis.economy.network.EconomyPluginMessageListener;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Main entry point for the Paper server module. */
public final class MinePolisEconomy extends JavaPlugin {

    private EconomySettings economySettings;
    private volatile AccountService accountService;
    private volatile MySqlAccountRepository accountRepository;
    private volatile MySqlCosmeticsRepository cosmeticsRepository;
    private ExecutorService databaseExecutor;
    private CompletableFuture<MySqlAccountRepository> databaseStartup;
    private volatile boolean shuttingDown;
    private EconomyPluginMessageListener pluginMessageListener;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        final DatabaseSettings databaseSettings;
        try {
            economySettings = EconomySettings.load(this);
            databaseSettings = DatabaseSettings.load(getConfig());
        } catch (IllegalArgumentException exception) {
            getLogger().severe("Invalid config.yml: " + exception.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        pluginMessageListener = new EconomyPluginMessageListener(this);
        EconomyCommand economyCommand = new EconomyCommand(this);
        getCommand("eco").setExecutor(economyCommand);
        getCommand("eco").setTabCompleter(economyCommand);
        getServer().getMessenger().registerIncomingPluginChannel(
                this, EconomyProtocol.REQUEST_CHANNEL, pluginMessageListener);
        getServer().getMessenger().registerOutgoingPluginChannel(this, EconomyProtocol.RESPONSE_CHANNEL);
        getServer().getPluginManager().registerEvents(pluginMessageListener, this);

        databaseExecutor = Executors.newFixedThreadPool(
                Math.min(databaseSettings.maximumPoolSize(), 4),
                runnable -> {
                    Thread thread = new Thread(runnable, "MinePolisEconomy-Database");
                    thread.setDaemon(true);
                    return thread;
                }
        );

        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setPoolName("MinePolisEconomy-MySQL");
        hikariConfig.setJdbcUrl(databaseSettings.jdbcUrl());
        hikariConfig.setUsername(databaseSettings.username());
        hikariConfig.setPassword(databaseSettings.password());
        hikariConfig.setMaximumPoolSize(databaseSettings.maximumPoolSize());
        hikariConfig.setConnectionTimeout(databaseSettings.connectionTimeoutMillis());

        getLogger().info("Connecting to MySQL asynchronously...");

        databaseStartup = CompletableFuture
                .supplyAsync(() -> new HikariDataSource(hikariConfig), databaseExecutor)
                .thenCompose(dataSource -> {
                    MySqlAccountRepository repository =
                            new MySqlAccountRepository(dataSource, databaseExecutor, true);
                    MySqlCosmeticsRepository cosmetics =
                            new MySqlCosmeticsRepository(dataSource, databaseExecutor);

                    return repository.initializeSchema()
                            .thenCompose(ignored -> cosmetics.initializeSchema())
                            .thenApply(ignored -> {
                                cosmeticsRepository = cosmetics;
                                return repository;
                            })
                            .whenComplete((readyRepository, error) -> {
                                if (error != null) {
                                    repository.close();
                                }
                            });
                });

        databaseStartup.whenComplete((repository, error) -> {
            if (error != null) {
                Throwable cause = unwrap(error);
                getLogger().severe("MySQL initialization failed: " + cause.getMessage());

                if (!shuttingDown) {
                    try {
                        getServer().getScheduler().runTask(this,
                                () -> getServer().getPluginManager().disablePlugin(this));
                    } catch (RuntimeException ignored) {
                        getLogger().severe("Could not schedule plugin shutdown after database failure.");
                    }
                }
                return;
            }

            accountRepository = repository;

            if (shuttingDown) {
                repository.close();
                accountRepository = null;
                return;
            }

            try {
                getServer().getScheduler().runTask(this, () -> initializeEconomy(repository));
            } catch (RuntimeException exception) {
                getLogger().severe("Could not schedule economy initialization: "
                        + exception.getMessage());
                repository.close();
                accountRepository = null;
            }
        });
    }

    private void initializeEconomy(MySqlAccountRepository repository) {
        if (shuttingDown || !isEnabled() || accountRepository != repository) {
            repository.close();
            return;
        }

        AccountService service = new AccountService(
                repository,
                economySettings.startingBalance(),
                economySettings.decimalPlaces(),
                pluginMessageListener::publishBalance
        );
        accountService = service;

        PlayerJoinListener joinListener = new PlayerJoinListener(this);
        getServer().getPluginManager().registerEvents(joinListener, this);

        getLogger().info("Paper <-> NeoForge economy messaging is enabled.");
        getServer().getOnlinePlayers().forEach(
                player -> joinListener.loadAccount(player.getUniqueId())
        );

        getLogger().info("MySQL connected. Account table is ready.");
        getLogger().info("Player account loading is enabled.");
        getLogger().info("MinePolis Economy enabled.");
        getLogger().info("Currency: " + economySettings.currencyName()
                + " (" + economySettings.currencySymbol() + ")");
        getLogger().info("Starting balance: "
                + economySettings.startingBalance().toPlainString());
    }

    public EconomySettings getEconomySettings() {
        if (economySettings == null) {
            throw new IllegalStateException("Economy settings are not initialized.");
        }
        return economySettings;
    }

    public AccountService getAccountService() {
        AccountService service = accountService;
        if (service == null) {
            throw new IllegalStateException("The database is not ready yet.");
        }
        return service;
    }

    public MySqlCosmeticsRepository getCosmeticsRepository() {
        MySqlCosmeticsRepository repository = cosmeticsRepository;
        if (repository == null) {
            throw new IllegalStateException("The cosmetics database is not ready yet.");
        }
        return repository;
    }

    @Override
    public void onDisable() {
        shuttingDown = true;
        accountService = null;
        cosmeticsRepository = null;

        getServer().getMessenger().unregisterIncomingPluginChannel(this);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this);
        pluginMessageListener = null;

        MySqlAccountRepository repository = accountRepository;
        accountRepository = null;
        if (repository != null) {
            repository.close();
        }

        CompletableFuture<MySqlAccountRepository> startup = databaseStartup;
        if (startup != null && !startup.isDone()) {
            startup.whenComplete((readyRepository, error) -> shutdownDatabaseExecutor());
        } else {
            shutdownDatabaseExecutor();
        }

        getLogger().info("MinePolis Economy disabled.");
    }

    private void shutdownDatabaseExecutor() {
        ExecutorService executor = databaseExecutor;
        databaseExecutor = null;
        if (executor != null) {
            executor.shutdown();
        }
    }

    private static Throwable unwrap(Throwable throwable) {
        Throwable current = throwable;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args
    ) {
        if (!command.getName().equalsIgnoreCase("minepolis")) {
            return false;
        }

        sender.sendMessage("§d§lMinePolis §8» §fЭкономическая система находится в разработке.");
        return true;
    }
}
