package ru.minepolis.economy;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import ru.minepolis.common.EconomyProtocol;
import ru.minepolis.economy.account.AccountService;
import ru.minepolis.economy.command.EconomyCommand;
import ru.minepolis.economy.account.MySqlAccountRepository;
import ru.minepolis.economy.account.RestrictedOfferService;
import java.math.BigDecimal;
import java.util.UUID;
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
    private volatile RestrictedOfferService restrictedOfferService;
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
                    RestrictedOfferService offers = new RestrictedOfferService(dataSource, databaseExecutor);
                    restrictedOfferService = offers;

                    return repository.initializeSchema()
                            .thenCompose(ignored -> offers.initializeSchema())
                            .thenApply(ignored -> repository)
                            .whenComplete((readyRepository, error) -> {
                                if (error != null) {
                                    restrictedOfferService = null;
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

    public RestrictedOfferService getRestrictedOfferService() {
        RestrictedOfferService service = restrictedOfferService;
        if (service == null || accountService == null) {
            throw new IllegalStateException("The database is not ready yet.");
        }
        return service;
    }

    @Override
    public void onDisable() {
        shuttingDown = true;
        accountService = null;
        restrictedOfferService = null;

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

    private boolean handleRestrictedOffersCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("minepolis.economy.admin")) {
            sender.sendMessage("§cНедостаточно прав.");
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage("§e/mp offers create <key> <price> <тираж> <RARITY> <название>");
            sender.sendMessage("§e/mp offers <disable|enable|archive> <UUID>");
            return true;
        }
        final RestrictedOfferService offers;
        try {
            offers = getRestrictedOfferService();
        } catch (IllegalStateException exception) {
            sender.sendMessage("§cБаза данных ещё запускается.");
            return true;
        }

        String action = args[1].toLowerCase(java.util.Locale.ROOT);
        if ("create".equals(action)) {
            if (args.length < 7) {
                sender.sendMessage("§cИспользование: /mp offers create <key> <price> <тираж> <RARITY> <название>");
                return true;
            }
            final BigDecimal price;
            final int supply;
            try {
                price = new BigDecimal(args[3]);
                supply = Integer.parseInt(args[4]);
            } catch (NumberFormatException exception) {
                sender.sendMessage("§cЦена или тираж указаны неверно.");
                return true;
            }
            String title = String.join(" ", java.util.Arrays.copyOfRange(args, 6, args.length));
            offers.createOffer(args[2], title, "Эксклюзивное предложение MinePolis.",
                    args[5].toUpperCase(java.util.Locale.ROOT), price, supply)
                    .whenComplete((id, error) -> getServer().getScheduler().runTask(this, () -> {
                        if (error != null) {
                            getLogger().warning("Could not create restricted offer: " + error.getMessage());
                            sender.sendMessage("§cНе удалось создать предложение. Проверь ключ, цену и тираж.");
                        } else sender.sendMessage("§aПредложение создано. ID: §f" + id
                                + " §7(ключ: " + args[2] + ", тираж: " + supply + ")");
                    }));
            return true;
        }

        if (args.length != 3) {
            sender.sendMessage("§cУкажи UUID предложения.");
            return true;
        }
        final UUID offerId;
        try {
            offerId = UUID.fromString(args[2]);
        } catch (IllegalArgumentException exception) {
            sender.sendMessage("§cНекорректный UUID предложения.");
            return true;
        }
        String operation = switch (action) {
            case "disable" -> "DISABLE";
            case "enable" -> "ENABLE";
            case "archive" -> "ARCHIVE";
            default -> null;
        };
        if (operation == null) {
            sender.sendMessage("§cНеизвестное действие. Используй disable, enable или archive.");
            return true;
        }
        offers.changeStatus(offerId, operation).whenComplete((changed, error) ->
                getServer().getScheduler().runTask(this, () -> {
                    if (error != null) {
                        getLogger().warning("Could not change restricted offer status: " + error.getMessage());
                        sender.sendMessage("§cНе удалось изменить предложение.");
                    } else if (!changed) {
                        sender.sendMessage("§eПредложение не найдено или его статус нельзя изменить.");
                    } else sender.sendMessage("§aСтатус предложения обновлён.");
                }));
        return true;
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

        if (args.length > 0 && args[0].equalsIgnoreCase("offers")) {
            return handleRestrictedOffersCommand(sender, args);
        }
        sender.sendMessage("§d§lMinePolis §8» §fИспользование: /mp offers <create|disable|enable|archive>");
        return true;
    }
}
