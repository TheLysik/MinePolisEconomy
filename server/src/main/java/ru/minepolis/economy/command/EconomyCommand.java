package ru.minepolis.economy.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import ru.minepolis.common.CurrencyFormatter;
import ru.minepolis.economy.EconomySettings;
import ru.minepolis.economy.MinePolisEconomy;
import ru.minepolis.economy.account.AccountOperationResult;
import ru.minepolis.economy.account.BankOperationResult;
import ru.minepolis.economy.account.EconomyAccount;
import ru.minepolis.economy.account.TransferOperationResult;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletionStage;
import java.util.logging.Level;

/**
 * Administrative and player-facing commands for the economy.
 * All balance changes go through AccountService; this class never edits SQL directly.
 */
public final class EconomyCommand implements CommandExecutor, TabCompleter {

    private static final String ADMIN_PERMISSION = "minepolis.economy.admin";
    private final MinePolisEconomy plugin;

    public EconomyCommand(MinePolisEconomy plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendUsage(sender);
            return true;
        }

        try {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "balance", "bal" -> handleBalance(sender, args);
                case "give" -> handleAdminMutation(sender, args, true);
                case "take" -> handleAdminMutation(sender, args, false);
                case "pay" -> handlePay(sender, args);
                case "history", "transactions" -> handleHistory(sender, args);
                case "bank" -> handleBank(sender, args);
                default -> sendUsage(sender);
            }
        } catch (IllegalStateException exception) {
            sender.sendMessage("§cЭкономика ещё запускается. Попробуй через несколько секунд.");
        }
        return true;
    }

    private void handleBalance(CommandSender sender, String[] args) {
        if (args.length > 2) {
            sendUsage(sender);
            return;
        }

        Player target;
        if (args.length == 1) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§cИз консоли используй: /eco balance <игрок>");
                return;
            }
            target = player;
        } else {
            if (!sender.hasPermission(ADMIN_PERMISSION)) {
                sender.sendMessage("§cУ тебя нет прав на просмотр баланса другого игрока.");
                return;
            }
            target = findOnlinePlayer(args[1]);
            if (target == null) {
                sender.sendMessage("§cИгрок должен находиться на сервере.");
                return;
            }
        }

        CompletionStage<EconomyAccount> operation =
                plugin.getAccountService().getOrCreateAccount(target.getUniqueId());
        completeOnMainThread(operation, sender, (account, error) -> {
            if (error != null) {
                reportFailure(sender, "Не удалось получить баланс.", error);
            } else {
                sendBalance(sender, target.getName(), (EconomyAccount) account);
            }
        });
    }

    private void handleAdminMutation(CommandSender sender, String[] args, boolean deposit) {
        if (!sender.hasPermission(ADMIN_PERMISSION)) {
            sender.sendMessage("§cНедостаточно прав.");
            return;
        }
        if (args.length != 3) {
            sendUsage(sender);
            return;
        }

        Player target = findOnlinePlayer(args[1]);
        if (target == null) {
            sender.sendMessage("§cИгрок должен находиться на сервере.");
            return;
        }

        BigDecimal amount = parseAmount(sender, args[2]);
        if (amount == null) {
            return;
        }

        java.util.UUID actorId = sender instanceof Player actor ? actor.getUniqueId() : null;
        String reason = deposit ? "Административное начисление" : "Административное снятие";
        CompletionStage<AccountOperationResult> operation = plugin.getAccountService()
                .getOrCreateAccount(target.getUniqueId())
                .thenCompose(ignored -> deposit
                        ? plugin.getAccountService().deposit(target.getUniqueId(), amount, actorId, reason)
                        : plugin.getAccountService().withdraw(target.getUniqueId(), amount, actorId, reason));

        completeOnMainThread(operation, sender, (result, error) -> {
            if (error != null) {
                reportFailure(sender, "Не удалось изменить баланс.", error);
                return;
            }

            if (result.successful()) {
                String action = deposit ? "Начислено" : "Снято";
                sender.sendMessage("§a" + action + " §f" + formatMoney(amount)
                        + " §aигроку §f" + target.getName() + "§a. Новый баланс: §f"
                        + formatBalance(result.account().balance()) + " " + currencyName(result.account().balance()));
                if (target.isOnline() && !target.equals(sender)) {
                    target.sendMessage("§eТвой баланс изменён администратором. Новый баланс: §f"
                            + formatBalance(result.account().balance()) + " " + currencyName(result.account().balance()));
                }
                return;
            }

            switch (result.status()) {
                case ACCOUNT_NOT_FOUND -> sender.sendMessage(
                        "§cАккаунт игрока не найден. Пусть он перезайдёт на сервер.");
                case INSUFFICIENT_FUNDS -> sender.sendMessage("§cУ игрока недостаточно средств.");
                case INVALID_AMOUNT -> sender.sendMessage("§cНекорректная сумма или слишком много знаков после запятой.");
                default -> sender.sendMessage("§cОперация не выполнена.");
            }
        });
    }

    private void handlePay(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cПеревод доступен только игрокам.");
            return;
        }
        if (args.length != 3) {
            sendUsage(sender);
            return;
        }

        Player recipient = findOnlinePlayer(args[1]);
        if (recipient == null) {
            sender.sendMessage("§cПолучатель должен находиться на сервере.");
            return;
        }

        BigDecimal amount = parseAmount(sender, args[2]);
        if (amount == null) {
            return;
        }

        CompletionStage<TransferOperationResult> operation = plugin.getAccountService()
                .getOrCreateAccount(player.getUniqueId())
                .thenCompose(ignored -> plugin.getAccountService()
                        .getOrCreateAccount(recipient.getUniqueId()))
                .thenCompose(ignored -> plugin.getAccountService()
                        .transfer(player.getUniqueId(), recipient.getUniqueId(), amount));

        completeOnMainThread(operation, sender, (result, error) -> {
            if (error != null) {
                reportFailure(sender, "Не удалось выполнить перевод.", error);
                return;
            }

            if (result.successful()) {
                sender.sendMessage("§aТы перевёл §f" + formatMoney(amount) + " §aигроку §f"
                        + recipient.getName() + "§a. Остаток: §f"
                        + formatBalance(result.senderAccount().balance()) + " " + currencyName(result.senderAccount().balance()));
                if (recipient.isOnline()) {
                    recipient.sendMessage("§aИгрок §f" + player.getName() + " §aперевёл тебе §f"
                            + formatMoney(amount) + "§a. Баланс: §f"
                            + formatBalance(result.recipientAccount().balance()) + " " + currencyName(result.recipientAccount().balance()));
                }
                return;
            }

            switch (result.status()) {
                case SAME_ACCOUNT -> sender.sendMessage("§cНельзя переводить деньги самому себе.");
                case INVALID_AMOUNT -> sender.sendMessage(
                        "§cНекорректная сумма или слишком много знаков после запятой.");
                case INSUFFICIENT_FUNDS -> sender.sendMessage("§cНедостаточно средств.");
                case SENDER_NOT_FOUND -> sender.sendMessage(
                        "§cТвой аккаунт не найден. Перезайди на сервер.");
                case RECIPIENT_NOT_FOUND -> sender.sendMessage(
                        "§cАккаунт получателя не найден. Пусть он перезайдёт на сервер.");
                default -> sender.sendMessage("§cПеревод не выполнен.");
            }
        });
    }


    private void handleBank(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cБанк доступен только игрокам.");
            return;
        }
        if (args.length == 1) {
            CompletionStage<BigDecimal> operation = plugin.getAccountService()
                    .getBankBalance(player.getUniqueId());
            completeOnMainThread(operation, sender, (balance, error) -> {
                if (error != null) {
                    reportFailure(sender, "Не удалось получить банковский баланс.", error);
                    return;
                }
                sender.sendMessage("§d§lMinePolis §8» §fБанковский счёт: §d"
                        + formatBalance(balance) + " " + currencyName(balance));
            });
            return;
        }
        if (args.length != 3) {
            sender.sendMessage("§cИспользование: /eco bank [deposit|withdraw] <сумма>");
            return;
        }

        boolean deposit;
        if (args[1].equalsIgnoreCase("deposit")) deposit = true;
        else if (args[1].equalsIgnoreCase("withdraw")) deposit = false;
        else {
            sender.sendMessage("§cИспользование: /eco bank [deposit|withdraw] <сумма>");
            return;
        }

        BigDecimal amount = parseAmount(sender, args[2]);
        if (amount == null) return;
        CompletionStage<BankOperationResult> operation = plugin.getAccountService()
                .getOrCreateAccount(player.getUniqueId())
                .thenCompose(ignored -> deposit
                        ? plugin.getAccountService().depositToBank(player.getUniqueId(), amount)
                        : plugin.getAccountService().withdrawFromBank(player.getUniqueId(), amount));
        completeOnMainThread(operation, sender, (result, error) -> {
            if (error != null) {
                reportFailure(sender, "Не удалось выполнить банковскую операцию.", error);
                return;
            }
            if (result.successful()) {
                sender.sendMessage("§a" + (deposit ? "Пополнение" : "Снятие")
                        + " выполнено: §f" + formatMoney(amount));
                sender.sendMessage("§7Кошелёк: §f" + formatBalance(result.walletAccount().balance())
                        + " §8| §7Банк: §f" + formatBalance(result.bankBalance()));
                return;
            }
            switch (result.status()) {
                case ACCOUNT_NOT_FOUND -> sender.sendMessage("§cАккаунт не найден. Перезайди на сервер.");
                case INSUFFICIENT_FUNDS -> sender.sendMessage("§cНедостаточно средств на выбранном счёте.");
                case INVALID_AMOUNT -> sender.sendMessage("§cНекорректная сумма.");
                default -> sender.sendMessage("§cБанковская операция не выполнена.");
            }
        });
    }

    private void handleHistory(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cИстория доступна только игроку.");
            return;
        }
        if (args.length > 2) {
            sender.sendMessage("§cИспользование: /eco history [страница]");
            return;
        }
        int page = 1;
        if (args.length == 2) {
            try {
                page = Integer.parseInt(args[1]);
                if (page < 1 || page > 100000) throw new NumberFormatException();
            } catch (NumberFormatException exception) {
                sender.sendMessage("§cНомер страницы должен быть от 1 до 100000.");
                return;
            }
        }
        final int currentPage = page;
        CompletionStage<List<ru.minepolis.economy.account.EconomyTransaction>> operation =
                plugin.getAccountService().findRecentTransactions(player.getUniqueId(), 10, (page - 1) * 10);
        completeOnMainThread(operation, sender, (entries, error) -> {
            if (error != null) {
                reportFailure(sender, "Не удалось загрузить историю операций.", error);
                return;
            }
            sender.sendMessage("§d§lMinePolis §8» §fИстория операций §7(страница " + currentPage + ")");
            if (entries.isEmpty()) {
                sender.sendMessage("§7На этой странице операций нет.");
                return;
            }
            for (var entry : entries) {
                String sign = switch (entry.type()) {
                    case "TRANSFER_SENT", "ADMIN_WITHDRAW", "BANK_DEPOSIT" -> "§c−";
                    case "TRANSFER_RECEIVED", "ADMIN_DEPOSIT", "BANK_WITHDRAW" -> "§a+";
                    default -> "§f";
                };
                String other = entry.counterpartyId() == null ? "" : " §7(" + entry.counterpartyId().toString().substring(0, 8) + ")";
                sender.sendMessage(sign + formatMoney(entry.amount()) + other + " §8| §7" + entry.reason());
                sender.sendMessage("  §8Баланс: §f" + formatBalance(entry.balanceBefore()) + " §7→ §f"
                        + formatBalance(entry.balanceAfter()) + " §8| §7" + entry.createdAt());
            }
            sender.sendMessage("§7Следующая: §f/eco history " + (currentPage + 1));
        });
    }

    private BigDecimal parseAmount(CommandSender sender, String input) {
        if (input.length() > 32) {
            sender.sendMessage("§cСлишком длинное значение суммы.");
            return null;
        }
        try {
            BigDecimal amount = new BigDecimal(input);
            if (amount.signum() <= 0) {
                sender.sendMessage("§cСумма должна быть больше нуля.");
                return null;
            }
            int decimalPlaces = plugin.getEconomySettings().decimalPlaces();
            if (amount.compareTo(new BigDecimal("999999999999999.9999")) > 0) {
                sender.sendMessage("§cСумма превышает максимально допустимое значение.");
                return null;
            }
            if (amount.stripTrailingZeros().scale() > decimalPlaces) {
                sender.sendMessage("§cДля этой валюты разрешено знаков после запятой: "
                        + decimalPlaces + ".");
                return null;
            }
            return amount;
        } catch (NumberFormatException exception) {
            sender.sendMessage("§cУкажи корректную сумму, например: 125 или 12.50.");
            return null;
        }
    }

    private <T> void completeOnMainThread(
            CompletionStage<T> operation,
            CommandSender sender,
            CompletionHandler<T> handler
    ) {
        operation.whenComplete((result, error) -> {
            try {
                plugin.getServer().getScheduler().runTask(plugin, () -> handler.accept(result, error));
            } catch (RuntimeException exception) {
                if (plugin.isEnabled()) {
                    plugin.getLogger().log(Level.FINE, "Could not schedule economy command response.", exception);
                }
            }
        });
    }

    private void reportFailure(CommandSender sender, String message, Throwable error) {
        plugin.getLogger().log(Level.SEVERE, message, error);
        sender.sendMessage("§c" + message + " Подробности записаны в консоль.");
    }

    private void sendBalance(CommandSender sender, String playerName, EconomyAccount account) {
        EconomySettings settings = plugin.getEconomySettings();
        sender.sendMessage("§d§lMinePolis §8» §fБаланс §d" + playerName + "§f: "
                + settings.currencySymbol() + " " + formatBalance(account.balance())
                + " §7" + currencyName(account.balance()));
    }

    private String formatMoney(BigDecimal amount) {
        return formatBalance(amount) + " " + currencyName(amount);
    }

    private String currencyName(BigDecimal amount) {
        return CurrencyFormatter.formatName(amount, plugin.getEconomySettings().currencyName());
    }

    private String formatBalance(BigDecimal amount) {
        return amount.setScale(plugin.getEconomySettings().decimalPlaces()).toPlainString();
    }

    private Player findOnlinePlayer(String name) {
        for (Player online : plugin.getServer().getOnlinePlayers()) {
            if (online.getName().equalsIgnoreCase(name)) {
                return online;
            }
        }
        return null;
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage("§d§lMinePolis Economy §8— §fкоманды:");
        sender.sendMessage("§f/eco balance §7— свой баланс");
        sender.sendMessage("§f/eco pay <игрок> <сумма> §7— перевод игроку");
        sender.sendMessage("§f/eco history [страница] §7— история операций");
        sender.sendMessage("§f/eco bank §7— банковский баланс");
        sender.sendMessage("§f/eco bank deposit <сумма> §7— положить в банк");
        sender.sendMessage("§f/eco bank withdraw <сумма> §7— снять из банка");
        if (sender.hasPermission(ADMIN_PERMISSION)) {
            sender.sendMessage("§f/eco balance <игрок> §7— баланс игрока");
            sender.sendMessage("§f/eco give <игрок> <сумма> §7— начислить деньги");
            sender.sendMessage("§f/eco take <игрок> <сумма> §7— снять деньги");
        }
    }

    @Override
    public List<String> onTabComplete(
            CommandSender sender,
            Command command,
            String alias,
            String[] args
    ) {
        if (args.length == 1) {
            List<String> options = new ArrayList<>(List.of("balance", "pay", "history", "bank"));
            if (sender.hasPermission(ADMIN_PERMISSION)) {
                options.addAll(List.of("give", "take"));
            }
            return matching(options, args[0]);
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("bank")) {
            return matching(List.of("deposit", "withdraw"), args[1]);
        }

        if (args.length == 2 && (args[0].equalsIgnoreCase("pay")
                || args[0].equalsIgnoreCase("balance") && sender.hasPermission(ADMIN_PERMISSION)
                || (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("take"))
                    && sender.hasPermission(ADMIN_PERMISSION))) {
            return matching(plugin.getServer().getOnlinePlayers().stream()
                    .map(Player::getName).toList(), args[1]);
        }
        return List.of();
    }

    private List<String> matching(List<String> values, String prefix) {
        String normalized = prefix.toLowerCase(Locale.ROOT);
        return values.stream()
                .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(normalized))
                .toList();
    }

    @FunctionalInterface
    private interface CompletionHandler<T> {
        void accept(T result, Throwable error);
    }
}
