package ru.minepolis.economy;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import ru.minepolis.common.EconomyProtocol;
import ru.minepolis.common.EconomyMessage;
import ru.minepolis.economy.account.AccountService;
import ru.minepolis.economy.command.EconomyCommand;
import ru.minepolis.economy.account.MySqlAccountRepository;
import ru.minepolis.economy.account.RestrictedOfferService;
import java.math.BigDecimal;
import java.util.UUID;
import ru.minepolis.economy.listener.PlayerJoinListener;
import ru.minepolis.economy.network.EconomyPluginMessageListener;
import ru.minepolis.economy.metro.MetroRepository;
import ru.minepolis.economy.metro.MetroCommand;
import ru.minepolis.economy.cosmetic.CosmeticRepository;
import javax.sql.DataSource;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Main entry point for the Paper server module. */
public final class MinePolisEconomy extends JavaPlugin {

    private EconomySettings economySettings;
    private volatile AccountService accountService;
    private volatile MySqlAccountRepository accountRepository;
    private volatile MetroRepository metroRepository;
    private volatile CosmeticRepository cosmeticRepository;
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
        MetroCommand metroCommand = new MetroCommand(this);
        getCommand("metro").setExecutor(metroCommand);
        getCommand("metro").setTabCompleter(metroCommand);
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
                    metroRepository = new MetroRepository(dataSource, databaseExecutor);
                    cosmeticRepository = new CosmeticRepository(dataSource, databaseExecutor);
                    restrictedOfferService = new RestrictedOfferService(dataSource, databaseExecutor);

                    return repository.initializeSchema()
                            .thenCompose(ignored -> metroRepository.initializeSchema())
                            .thenCompose(ignored -> cosmeticRepository.initializeSchema())
                            .thenCompose(ignored -> restrictedOfferService.initializeSchema())
                            .thenApply(ignored -> repository)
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

    /** Pushes the latest map to every online modded client after an admin edit. */
    public void broadcastMetroScheme() {
        MetroRepository repository = metroRepository;
        if (repository == null || !isEnabled()) return;
        repository.load().whenComplete((snapshot, error) -> {
            if (error != null || snapshot == null) {
                if (error != null) getLogger().warning("Could not publish metro scheme: " + error.getMessage());
                return;
            }
            byte[] payload;
            try {
                payload = EconomyProtocol.encode(new EconomyMessage.MetroResponse(snapshot.lines(), snapshot.stations()));
            } catch (IllegalArgumentException exception) {
                getLogger().warning("Metro scheme exceeds network limits: " + exception.getMessage());
                return;
            }
            try {
                getServer().getScheduler().runTask(this, () -> {
                    if (!isEnabled()) return;
                    getServer().getOnlinePlayers().forEach(player ->
                            player.sendPluginMessage(this, EconomyProtocol.RESPONSE_CHANNEL, payload));
                });
            } catch (RuntimeException exception) {
                if (isEnabled()) getLogger().fine("Could not schedule metro broadcast.");
            }
        });
    }

    public MetroRepository getMetroRepository() {
        MetroRepository repository = metroRepository;
        if (repository == null) throw new IllegalStateException("Metro database is not ready yet.");
        return repository;
    }

    public CosmeticRepository getCosmeticRepository() {
        CosmeticRepository repository = cosmeticRepository;
        if (repository == null) throw new IllegalStateException("The cosmetics database is not ready yet.");
        return repository;
    }

    public RestrictedOfferService getRestrictedOfferService() {
        RestrictedOfferService service = restrictedOfferService;
        if (service == null || accountService == null)
            throw new IllegalStateException("Restricted offers database is not ready yet.");
        return service;
    }

    public AccountService getAccountService() {
        AccountService service = accountService;
        if (service == null) {
            throw new IllegalStateException("The database is not ready yet.");
        }
        return service;
    }

    @Override
    public void onDisable() {
        shuttingDown = true;
        accountService = null;
        metroRepository = null;
        cosmeticRepository = null;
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

    private boolean handleRestrictedOffersCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("minepolis.economy.admin")) {
            sender.sendMessage("§cНедостаточно прав.");
            return true;
        }
        final RestrictedOfferService offers;
        try {
            offers = getRestrictedOfferService();
        } catch (IllegalStateException exception) {
            sender.sendMessage("§cБаза данных ещё запускается.");
            return true;
        }
        if (args.length < 2 || "help".equalsIgnoreCase(args[1])) {
            sender.sendMessage("§e/mp offers create <cosmetic_id> <price> <тираж>");
            sender.sendMessage("§e/mp offers list");
            sender.sendMessage("§e/mp offers <disable|enable|archive> <UUID>");
            return true;
        }
        String action = args[1].toLowerCase(java.util.Locale.ROOT);
        if ("create".equals(action)) {
            if (args.length != 5) {
                sender.sendMessage("§cИспользование: /mp offers create <cosmetic_id> <price> <тираж>");
                return true;
            }
            BigDecimal price;
            int supply;
            try {
                price = new BigDecimal(args[3]);
                supply = Integer.parseInt(args[4]);
            } catch (NumberFormatException exception) {
                sender.sendMessage("§cЦена или тираж указаны неверно.");
                return true;
            }
            offers.createOffer(args[2], price, supply, sender.getName()).whenComplete((id, error) ->
                    getServer().getScheduler().runTask(this, () -> {
                        if (error != null) {
                            getLogger().warning("Could not create restricted offer: " + error.getMessage());
                            sender.sendMessage("§cНе удалось создать предложение. Проверь ID косметики, цену и тираж.");
                        } else sender.sendMessage("§aПредложение создано. ID: §f" + id
                                + " §7(предмет: " + args[2] + ", тираж: " + supply + ")");
                    }));
            return true;
        }
        if ("list".equals(action)) {
            offers.findAllOffers().whenComplete((entries, error) ->
                    getServer().getScheduler().runTask(this, () -> {
                        if (error != null || entries == null) {
                            sender.sendMessage("§cНе удалось загрузить список предложений.");
                            return;
                        }
                        sender.sendMessage("§d§lMinePolis §8» §fОграниченные предложения:");
                        if (entries.isEmpty()) sender.sendMessage("§7Пока нет предложений.");
                        entries.forEach(entry -> sender.sendMessage("§7" + entry.id() + " §f"
                                + entry.title() + " §8| §f" + entry.soldCount() + "/"
                                + entry.totalSupply() + " §8| §f" + entry.status()));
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
            sender.sendMessage("§cНеизвестное действие.");
            return true;
        }
        offers.changeStatus(offerId, operation, sender.getName()).whenComplete((changed, error) ->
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
        sender.sendMessage("§d§lMinePolis §8» §fОткрой интерфейс командой /mp. Управление метро: /metro help.");
        return true;
    }
}
