package ru.minepolis.economy.network;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.messaging.PluginMessageListener;
import ru.minepolis.common.EconomyMessage;
import ru.minepolis.common.EconomyProtocol;
import ru.minepolis.common.CurrencyFormatter;
import ru.minepolis.economy.EconomySettings;
import ru.minepolis.economy.MinePolisEconomy;
import ru.minepolis.economy.account.AccountService;
import ru.minepolis.economy.account.EconomyAccount;
import ru.minepolis.economy.account.EconomyTransaction;
import ru.minepolis.economy.account.BankOperationResult;
import ru.minepolis.economy.account.TransferOperationResult;
import ru.minepolis.economy.account.EconomyContract;
import ru.minepolis.economy.account.ContractOperationResult;
import ru.minepolis.common.CosmeticCatalog;
import ru.minepolis.economy.cosmetic.CosmeticRepository;
import ru.minepolis.economy.account.RestrictedOfferService;

import java.math.BigDecimal;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

/** Handles bounded balance/history requests and balance pushes. */
public final class EconomyPluginMessageListener implements PluginMessageListener, Listener {
    private static final long REQUEST_COOLDOWN_NANOS = 500_000_000L;
    private static final int HISTORY_PAGE_SIZE = 10;
    private final MinePolisEconomy plugin;
    private final ConcurrentHashMap<RequestKey, Long> lastRequests = new ConcurrentHashMap<>();

    public EconomyPluginMessageListener(MinePolisEconomy plugin) { this.plugin = plugin; }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!EconomyProtocol.REQUEST_CHANNEL.equals(channel) || message == null
                || message.length > EconomyProtocol.MAX_MESSAGE_SIZE) return;
        final EconomyMessage decoded;
        try { decoded = EconomyProtocol.decode(message); }
        catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("Rejected malformed economy message from " + player.getUniqueId());
            return;
        }
        if (!(decoded instanceof EconomyMessage.RequestBalance)
                && !(decoded instanceof EconomyMessage.RequestHistory)
                && !(decoded instanceof EconomyMessage.RequestPlayers)
                && !(decoded instanceof EconomyMessage.RequestTransfer)
                && !(decoded instanceof EconomyMessage.RequestBankBalance)
                && !(decoded instanceof EconomyMessage.RequestBankOperation)
                && !(decoded instanceof EconomyMessage.RequestContracts)
                && !(decoded instanceof EconomyMessage.RequestCreateContract)
                && !(decoded instanceof EconomyMessage.RequestContractAction)
                && !(decoded instanceof EconomyMessage.RequestMetro)
                && !(decoded instanceof EconomyMessage.RequestCosmetics)
                && !(decoded instanceof EconomyMessage.RequestCosmeticPurchase)
                && !(decoded instanceof EconomyMessage.RequestCosmeticEquip)
                && !(decoded instanceof EconomyMessage.RequestCosmeticUnequip)
                && !(decoded instanceof EconomyMessage.RequestCosmeticPlayers)
                && !(decoded instanceof EconomyMessage.RequestRestrictedOffers)
                && !(decoded instanceof EconomyMessage.RequestBuyRestrictedOffer)) return;

        UUID playerId = player.getUniqueId();
        long now = System.nanoTime();
        RequestKey requestKey = new RequestKey(playerId, decoded.getClass());
        AtomicBoolean accepted = new AtomicBoolean();
        lastRequests.compute(requestKey, (ignored, previous) -> {
            if (previous == null || now - previous >= REQUEST_COOLDOWN_NANOS) {
                accepted.set(true);
                return now;
            }
            return previous;
        });
        if (!accepted.get()) {
            sendError(player, "request_cooldown");
            return;
        }

        final AccountService service;
        try { service = plugin.getAccountService(); }
        catch (IllegalStateException exception) { sendError(player, "database_not_ready"); return; }

        if (decoded instanceof EconomyMessage.RequestRestrictedOffers) {
            handleRestrictedOffersList(player);
        } else if (decoded instanceof EconomyMessage.RequestBuyRestrictedOffer request) {
            handleRestrictedOfferPurchase(player, request, service);
        } else if (decoded instanceof EconomyMessage.RequestCosmeticPlayers) {
            handleCosmeticPlayers(player, false);
        } else if (decoded instanceof EconomyMessage.RequestCosmetics) {
            handleCosmetics(player);
        } else if (decoded instanceof EconomyMessage.RequestCosmeticPurchase request) {
            handleCosmeticPurchase(player, request.cosmeticId(), service);
        } else if (decoded instanceof EconomyMessage.RequestCosmeticEquip request) {
            handleCosmeticEquip(player, request.cosmeticId());
        } else if (decoded instanceof EconomyMessage.RequestCosmeticUnequip) {
            try {
                plugin.getCosmeticRepository().unequip(playerId).whenComplete((ignored, error) ->
                        runOnMainThread(() -> {
                            if (error != null) {
                                plugin.getLogger().log(Level.WARNING, "Could not unequip cosmetic for " + playerId, error);
                                sendCosmeticAction(player, "FAILED", null);
                            } else {
                                sendCosmeticAction(player, "UNEQUIPPED", null);
                                handleCosmetics(player);
                                handleCosmeticPlayers(player, true);
                            }
                        }));
            } catch (IllegalStateException exception) { sendError(player, "cosmetics_not_ready"); }
        } else if (decoded instanceof EconomyMessage.RequestMetro) {
            try {
                plugin.getMetroRepository().load().whenComplete((snapshot, error) -> runOnMainThread(() -> {
                    if (error != null || snapshot == null) {
                        if (error != null) plugin.getLogger().log(Level.WARNING, "Could not load metro scheme.", error);
                        sendError(player, "metro_unavailable");
                    } else sendResponse(player, EconomyProtocol.encode(
                            new EconomyMessage.MetroResponse(snapshot.lines(), snapshot.stations())));
                }));
            } catch (IllegalStateException exception) { sendError(player, "metro_not_ready"); }
        } else if (decoded instanceof EconomyMessage.RequestBalance) {
            service.getOrCreateAccount(playerId).whenComplete((account, error) -> {
                if (error != null || account == null) {
                    if (error != null) plugin.getLogger().log(Level.WARNING, "Could not load account for " + playerId, error);
                    sendError(player, "account_unavailable");
                } else sendBalance(player, account);
            });
        } else if (decoded instanceof EconomyMessage.RequestBankBalance) {
            service.getBankBalance(playerId).whenComplete((balance, error) -> {
                if (error != null || balance == null) {
                    if (error != null) plugin.getLogger().log(Level.WARNING,
                            "Could not load bank balance for " + playerId, error);
                    sendError(player, "bank_unavailable");
                } else sendResponse(player, EconomyProtocol.encode(new EconomyMessage.BankBalanceResponse(balance)));
            });
        } else if (decoded instanceof EconomyMessage.RequestBankOperation request) {
            handleBankOperation(player, request, service);
        } else if (decoded instanceof EconomyMessage.RequestPlayers) {
            sendOnlinePlayers(player);
        } else if (decoded instanceof EconomyMessage.RequestTransfer request) {
            handleTransfer(player, request, service);
        } else if (decoded instanceof EconomyMessage.RequestContracts request) {
            handleContractsList(player, request.filter(), service);
        } else if (decoded instanceof EconomyMessage.RequestCreateContract request) {
            handleContractCreate(player, request, service);
        } else if (decoded instanceof EconomyMessage.RequestContractAction request) {
            handleContractAction(player, request, service);
        } else if (decoded instanceof EconomyMessage.RequestHistory request) {
            int page = request.page();
            int offset;
            try { offset = Math.multiplyExact(page, HISTORY_PAGE_SIZE); }
            catch (ArithmeticException exception) { sendError(player, "invalid_history_page"); return; }
            service.findRecentTransactions(playerId, HISTORY_PAGE_SIZE + 1, offset).whenComplete((entries, error) -> {
                if (error != null || entries == null) {
                    if (error != null) plugin.getLogger().log(Level.WARNING, "Could not load history for " + playerId, error);
                    sendError(player, "history_unavailable");
                    return;
                }
                boolean hasNext = entries.size() > HISTORY_PAGE_SIZE;
                List<EconomyTransaction> pageEntries = entries.subList(0, Math.min(HISTORY_PAGE_SIZE, entries.size()));
                sendHistory(player, page, hasNext, pageEntries);
            });
        }
    }





    private void handleRestrictedOffersList(Player player) {
        UUID playerId = player.getUniqueId();
        try {
            plugin.getRestrictedOfferService().findOffers(playerId).whenComplete((entries, error) ->
                    runOnMainThread(() -> {
                        if (error != null || entries == null) {
                            if (error != null) plugin.getLogger().log(Level.WARNING,
                                    "Could not load restricted offers for " + playerId, error);
                            sendError(player, "restricted_offers_unavailable");
                            return;
                        }
                        List<EconomyMessage.RestrictedOfferEntry> response = entries.stream()
                                .map(entry -> new EconomyMessage.RestrictedOfferEntry(entry.id(),
                                        entry.cosmeticId(), entry.title(), entry.description(), entry.rarity(),
                                        entry.price(), entry.totalSupply(), entry.soldCount(),
                                        entry.status(), entry.ownedSerialNumber()))
                                .toList();
                        sendResponse(player, EconomyProtocol.encode(
                                new EconomyMessage.RestrictedOffersResponse(response)));
                    }));
        } catch (IllegalStateException exception) {
            sendError(player, "restricted_offers_not_ready");
        }
    }

    private void handleRestrictedOfferPurchase(Player player,
                                                EconomyMessage.RequestBuyRestrictedOffer request,
                                                AccountService service) {
        UUID playerId = player.getUniqueId();
        try {
            service.getOrCreateAccount(playerId)
                    .thenCompose(ignored -> plugin.getRestrictedOfferService()
                            .purchase(playerId, request.offerId(), request.operationId()))
                    .whenComplete((result, error) -> runOnMainThread(() -> {
                        if (error != null || result == null) {
                            if (error != null) plugin.getLogger().log(Level.WARNING,
                                    "Restricted offer purchase failed for " + playerId, error);
                            sendResponse(player, EconomyProtocol.encode(
                                    new EconomyMessage.RestrictedOfferPurchaseResponse(
                                            "FAILED", request.offerId(), null, null)));
                            return;
                        }
                        sendResponse(player, EconomyProtocol.encode(
                                new EconomyMessage.RestrictedOfferPurchaseResponse(
                                        result.status(), request.offerId(),
                                        result.serialNumber(), result.balance())));
                        if (result.account() != null && "SUCCESS".equals(result.status())) {
                            publishBalance(result.account());
                            handleCosmetics(player);
                            handleCosmeticPlayers(player, true);
                        }
                        handleRestrictedOffersList(player);
                    }));
        } catch (IllegalStateException exception) {
            sendError(player, "restricted_offers_not_ready");
        }
    }

    private void handleCosmeticPlayers(Player requester, boolean broadcast) {
        final CosmeticRepository repository;
        try { repository = plugin.getCosmeticRepository(); }
        catch (IllegalStateException exception) { if (!broadcast) sendError(requester, "cosmetics_not_ready"); return; }
        repository.findEquippedForPlayers(plugin.getServer().getOnlinePlayers().stream()
                .map(Player::getUniqueId).limit(256).toList()).whenComplete((snapshot, error) -> runOnMainThread(() -> {
            if (error != null || snapshot == null) {
                if (error != null) plugin.getLogger().log(Level.WARNING, "Could not sync equipped cosmetics.", error);
                if (!broadcast) sendError(requester, "cosmetics_unavailable");
                return;
            }
            List<EconomyMessage.CosmeticPlayerEntry> entries = snapshot.entrySet().stream()
                    .map(entry -> new EconomyMessage.CosmeticPlayerEntry(entry.getKey(), entry.getValue()))
                    .toList();
            byte[] payload = EconomyProtocol.encode(new EconomyMessage.CosmeticPlayersResponse(entries));
            if (broadcast) {
                plugin.getServer().getOnlinePlayers().forEach(player -> sendResponse(player, payload));
            } else sendResponse(requester, payload);
        }));
    }

    private void handleCosmetics(Player player) {
        UUID playerId = player.getUniqueId();
        final CosmeticRepository repository;
        try { repository = plugin.getCosmeticRepository(); }
        catch (IllegalStateException exception) { sendError(player, "cosmetics_not_ready"); return; }
        repository.findOwned(playerId).thenCombine(repository.findEquipped(playerId),
                (owned, equipped) -> new Object[]{owned, equipped.orElse(null)})
                .whenComplete((result, error) -> runOnMainThread(() -> {
                    if (error != null || result == null) {
                        if (error != null) plugin.getLogger().log(Level.WARNING, "Could not load cosmetics for " + playerId, error);
                        sendError(player, "cosmetics_unavailable");
                        return;
                    }
                    @SuppressWarnings("unchecked")
                    List<String> owned = (List<String>) result[0];
                    String equipped = (String) result[1];
                    List<EconomyMessage.CosmeticEntry> items = CosmeticCatalog.all().stream()
                            .map(item -> new EconomyMessage.CosmeticEntry(item.id(), item.name(),
                                    item.description(), item.rarity(), item.type(), item.model(), item.price()))
                            .toList();
                    sendResponse(player, EconomyProtocol.encode(new EconomyMessage.CosmeticsResponse(items, owned, equipped)));
                }));
    }

    private void handleCosmeticPurchase(Player player, String cosmeticId, AccountService service) {
        CosmeticCatalog.Item item = CosmeticCatalog.find(cosmeticId);
        if (item == null) { sendCosmeticAction(player, "NOT_FOUND", cosmeticId); return; }
        UUID playerId = player.getUniqueId();
        final CosmeticRepository repository;
        try { repository = plugin.getCosmeticRepository(); }
        catch (IllegalStateException exception) { sendError(player, "cosmetics_not_ready"); return; }

        service.getOrCreateAccount(playerId)
                .thenCompose(ignored -> repository.purchase(playerId, cosmeticId,
                        BigDecimal.valueOf(item.price()), "Покупка косметики: " + item.name()))
                .whenComplete((result, error) -> runOnMainThread(() -> {
                    if (error != null || result == null) {
                        if (error != null) plugin.getLogger().log(Level.WARNING,
                                "Atomic cosmetic purchase failed for " + playerId, error);
                        sendCosmeticAction(player, "PURCHASE_FAILED", cosmeticId);
                        return;
                    }
                    switch (result.status()) {
                        case SUCCESS -> {
                            publishBalance(result.account());
                            sendCosmeticAction(player, "PURCHASED", cosmeticId);
                        }
                        case ALREADY_OWNED -> sendCosmeticAction(player, "ALREADY_OWNED", cosmeticId);
                        case INSUFFICIENT_FUNDS -> sendCosmeticAction(player, "INSUFFICIENT_FUNDS", cosmeticId);
                        case ACCOUNT_NOT_FOUND -> sendCosmeticAction(player, "PURCHASE_FAILED", cosmeticId);
                    }
                    handleCosmetics(player);
                }));
    }

    private void handleCosmeticEquip(Player player, String cosmeticId) {
        if (CosmeticCatalog.find(cosmeticId) == null) {
            sendCosmeticAction(player, "NOT_FOUND", cosmeticId);
            return;
        }
        UUID playerId = player.getUniqueId();
        try {
            plugin.getCosmeticRepository().equip(playerId, cosmeticId).whenComplete((equipped, error) ->
                    runOnMainThread(() -> {
                        if (error != null) {
                            plugin.getLogger().log(Level.WARNING, "Could not equip cosmetic for " + playerId, error);
                            sendCosmeticAction(player, "FAILED", cosmeticId);
                        } else if (!Boolean.TRUE.equals(equipped)) {
                            sendCosmeticAction(player, "NOT_OWNED", cosmeticId);
                        } else {
                            sendCosmeticAction(player, "EQUIPPED", cosmeticId);
                            handleCosmetics(player);
                            handleCosmeticPlayers(player, true);
                        }
                    }));
        } catch (IllegalStateException exception) { sendError(player, "cosmetics_not_ready"); }
    }

    private void sendCosmeticAction(Player player, String status, String cosmeticId) {
        sendResponse(player, EconomyProtocol.encode(new EconomyMessage.CosmeticActionResponse(status, cosmeticId)));
    }

    private void handleContractsList(Player player, int filter, AccountService service) {
        UUID playerId = player.getUniqueId();
        service.findContracts(playerId, filter).whenComplete((contracts, error) -> runOnMainThread(() -> {
            if (error != null || contracts == null) {
                if (error != null) plugin.getLogger().log(Level.WARNING, "Could not load contracts for " + playerId, error);
                sendError(player, "contracts_unavailable"); return;
            }
            List<EconomyMessage.ContractEntry> entries = new ArrayList<>(contracts.size());
            for (EconomyContract contract : contracts) {
                String creatorName = plugin.getServer().getOfflinePlayer(contract.creatorId()).getName();
                if (creatorName == null || creatorName.isBlank()) creatorName = "Неизвестный игрок";
                String workerName = contract.workerId() == null ? null
                        : plugin.getServer().getOfflinePlayer(contract.workerId()).getName();
                if (workerName != null && workerName.isBlank()) workerName = "Неизвестный игрок";
                entries.add(new EconomyMessage.ContractEntry(contract.id(), contract.creatorId(), contract.workerId(),
                        contract.title(), contract.description().length() > 120 ? contract.description().substring(0, 120) : contract.description(), contract.reward().stripTrailingZeros().toPlainString(),
                        contract.status().name(), creatorName, workerName, contract.createdAt().toEpochMilli()));
            }
            sendResponse(player, EconomyProtocol.encode(new EconomyMessage.ContractsResponse(filter, entries)));
        }));
    }

    private void handleContractCreate(Player player, EconomyMessage.RequestCreateContract request, AccountService service) {
        final BigDecimal reward;
        try { reward = new BigDecimal(request.reward()); }
        catch (NumberFormatException exception) { sendContractResult(player, "INVALID_AMOUNT", UUID.randomUUID()); return; }
        UUID playerId = player.getUniqueId();
        service.createContract(playerId, request.title(), request.description(), reward)
                .whenComplete((result, error) -> runOnMainThread(() -> {
                    if (error != null || result == null) {
                        if (error != null) plugin.getLogger().log(Level.WARNING, "Could not create contract for " + playerId, error);
                        sendContractResult(player, "FAILED", UUID.randomUUID());
                    } else sendContractResult(player, result.status().name(),
                            result.contract() == null ? UUID.randomUUID() : result.contract().id());
                    handleContractsList(player, 1, service);
                }));
    }

    private void handleContractAction(Player player, EconomyMessage.RequestContractAction request, AccountService service) {
        UUID playerId = player.getUniqueId();
        java.util.concurrent.CompletionStage<ContractOperationResult> operation = switch (request.action()) {
            case "ACCEPT" -> service.acceptContract(request.contractId(), playerId);
            case "SUBMIT" -> service.submitContract(request.contractId(), playerId);
            case "COMPLETE" -> service.completeContract(request.contractId(), playerId);
            case "CANCEL" -> service.cancelContract(request.contractId(), playerId);
            default -> null;
        };
        if (operation == null) { sendContractResult(player, "INVALID_ACTION", request.contractId()); return; }
        operation.whenComplete((result, error) -> runOnMainThread(() -> {
            if (error != null || result == null) {
                if (error != null) plugin.getLogger().log(Level.WARNING, "Contract action failed: " + request.action(), error);
                sendContractResult(player, "FAILED", request.contractId());
            } else {
                sendContractResult(player, result.status().name(), request.contractId());
                if (result.successful() && result.contract() != null)
                    notifyContractParticipants(player, request.action(), result.contract());
            }
            int refreshFilter = switch (request.action()) {
                case "ACCEPT" -> 0;
                case "SUBMIT" -> 2;
                case "COMPLETE", "CANCEL" -> 1;
                default -> 0;
            };
            handleContractsList(player, refreshFilter, service);
        }));
    }


    private void notifyContractParticipants(Player actor, String action, EconomyContract contract) {
        Player creator = plugin.getServer().getPlayer(contract.creatorId());
        Player worker = contract.workerId() == null ? null : plugin.getServer().getPlayer(contract.workerId());
        switch (action) {
            case "ACCEPT" -> {
                if (creator != null) creator.sendMessage("§aИгрок " + actor.getName()
                        + " принял вашу заявку «" + contract.title() + "».");
            }
            case "SUBMIT" -> {
                if (creator != null) creator.sendMessage("§eИгрок " + actor.getName()
                        + " отметил работу «" + contract.title()
                        + "» выполненной. Подтвердите её в разделе «Контракты».");
            }
            case "COMPLETE" -> {
                if (worker != null) worker.sendMessage("§aЗаказчик подтвердил выполнение «"
                        + contract.title() + "». Вам начислено " + contract.reward().stripTrailingZeros().toPlainString()
                        + " " + CurrencyFormatter.formatName(contract.reward(), "Арконы") + ".");
            }
            case "CANCEL" -> actor.sendMessage("§eЗаявка отменена. Зарезервированные Арконы возвращены.");
            default -> { }
        }
    }

    private void sendContractResult(Player player, String status, UUID contractId) {
        sendResponse(player, EconomyProtocol.encode(new EconomyMessage.ContractOperationResponse(status, contractId)));
    }

    private void handleBankOperation(Player player, EconomyMessage.RequestBankOperation request,
                                     AccountService service) {
        final BigDecimal amount;
        try {
            amount = new BigDecimal(request.amount());
        } catch (NumberFormatException exception) {
            sendBankOperationResult(player, "INVALID_AMOUNT", request.amount(), null, null);
            return;
        }

        UUID playerId = player.getUniqueId();
        service.getOrCreateAccount(playerId)
                .thenCompose(ignored -> request.deposit()
                        ? service.depositToBank(playerId, amount)
                        : service.withdrawFromBank(playerId, amount))
                .whenComplete((result, error) -> runOnMainThread(() -> {
                    if (error != null || result == null) {
                        if (error != null) plugin.getLogger().log(Level.WARNING,
                                "Bank operation failed for " + playerId, error);
                        sendBankOperationResult(player, "FAILED", request.amount(), null, null);
                        return;
                    }
                    EconomyAccount wallet = result.walletAccount();
                    sendBankOperationResult(player, result.status().name(), request.amount(),
                            wallet == null ? null : wallet.balance(), result.bankBalance());
                }));
    }

    private void sendBankOperationResult(Player player, String status, String amount,
                                         BigDecimal walletBalance, BigDecimal bankBalance) {
        sendResponse(player, EconomyProtocol.encode(new EconomyMessage.BankOperationResponse(
                status, amount, walletBalance, bankBalance)));
    }

    private void sendOnlinePlayers(Player requester) {
        List<EconomyMessage.PlayerEntry> players = plugin.getServer().getOnlinePlayers().stream()
                .filter(online -> !online.getUniqueId().equals(requester.getUniqueId()))
                .limit(50)
                .map(online -> new EconomyMessage.PlayerEntry(online.getUniqueId(), online.getName()))
                .toList();
        sendResponse(requester, EconomyProtocol.encode(new EconomyMessage.PlayersResponse(players)));
    }

    private void handleTransfer(Player sender, EconomyMessage.RequestTransfer request, AccountService service) {
        Player recipient = plugin.getServer().getPlayer(request.recipientId());
        if (recipient == null || !recipient.isOnline()) {
            sendTransferResult(sender, "RECIPIENT_OFFLINE", "Игрок не в сети", request.amount());
            return;
        }
        final BigDecimal amount;
        try { amount = new BigDecimal(request.amount()); }
        catch (NumberFormatException exception) {
            sendTransferResult(sender, "INVALID_AMOUNT", recipient.getName(), request.amount());
            return;
        }
        UUID senderId = sender.getUniqueId();
        UUID recipientId = recipient.getUniqueId();
        service.getOrCreateAccount(senderId)
                .thenCompose(ignored -> service.getOrCreateAccount(recipientId))
                .thenCompose(ignored -> service.transfer(senderId, recipientId, amount))
                .whenComplete((result, error) -> runOnMainThread(() -> {
                    if (error != null || result == null) {
                        if (error != null) plugin.getLogger().log(Level.WARNING,
                                "GUI transfer failed for " + senderId + " -> " + recipientId, error);
                        sendTransferResult(sender, "FAILED", recipient.getName(), request.amount());
                        return;
                    }
                    sendTransferResult(sender, result.status().name(), recipient.getName(), request.amount());
                }));
    }

    private void sendTransferResult(Player player, String status, String recipientName, String amount) {
        sendResponse(player, EconomyProtocol.encode(
                new EconomyMessage.TransferResponse(status, recipientName, amount)));
    }

    public void publishBalance(EconomyAccount account) {
        if (account == null) return;
        try {
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (!plugin.isEnabled()) return;
                Player player = plugin.getServer().getPlayer(account.playerId());
                if (player != null && player.isOnline())
                    player.sendPluginMessage(plugin, EconomyProtocol.RESPONSE_CHANNEL, encodeBalance(account));
            });
        } catch (RuntimeException exception) {
            if (plugin.isEnabled()) plugin.getLogger().log(Level.FINE, "Could not schedule balance update.", exception);
        }
    }

    private void sendHistory(Player player, int page, boolean hasNext, List<EconomyTransaction> transactions) {
        runOnMainThread(() -> {
            if (!player.isOnline()) return;
            List<EconomyMessage.TransactionEntry> entries = new ArrayList<>(transactions.size());
            for (EconomyTransaction transaction : transactions) {
                UUID otherId = transaction.counterpartyId();
                String otherName = otherId == null ? "Система"
                        : plugin.getServer().getOfflinePlayer(otherId).getName();
                if (otherName == null || otherName.isBlank()) otherName = "Неизвестный игрок";
                if (otherName.length() > 48) otherName = otherName.substring(0, 48);
                String reason = transaction.reason();
                if (reason == null || reason.isBlank()) reason = "Операция";
                if (reason.length() > 120) reason = reason.substring(0, 120);
                entries.add(new EconomyMessage.TransactionEntry(
                        transaction.type(), transaction.amount().stripTrailingZeros().toPlainString(),
                        transaction.balanceAfter().stripTrailingZeros().toPlainString(),
                        otherName, reason, transaction.createdAt().toEpochMilli()));
            }
            sendResponse(player, EconomyProtocol.encode(new EconomyMessage.HistoryResponse(page, hasNext, entries)));
        });
    }

    private void sendBalance(Player player, EconomyAccount account) { sendResponse(player, encodeBalance(account)); }

    private byte[] encodeBalance(EconomyAccount account) {
        EconomySettings settings = plugin.getEconomySettings();
        return EconomyProtocol.encode(new EconomyMessage.BalanceResponse(
                account.balance(), settings.currencyName(), settings.currencySymbol(), settings.decimalPlaces()));
    }

    private void sendError(Player player, String code) {
        sendResponse(player, EconomyProtocol.encode(new EconomyMessage.ErrorResponse(code)));
    }

    private void sendResponse(Player player, byte[] response) {
        runOnMainThread(() -> {
            if (plugin.isEnabled() && player.isOnline())
                player.sendPluginMessage(plugin, EconomyProtocol.RESPONSE_CHANNEL, response);
        });
    }

    private void runOnMainThread(Runnable task) {
        try {
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (plugin.isEnabled()) task.run();
            });
        } catch (RuntimeException exception) {
            if (plugin.isEnabled()) plugin.getLogger().log(Level.FINE, "Could not schedule economy response.", exception);
        }
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        plugin.getServer().getScheduler().runTaskLater(plugin,
                () -> { if (plugin.isEnabled()) handleCosmeticPlayers(event.getPlayer(), true); }, 20L);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        lastRequests.keySet().removeIf(key -> key.playerId().equals(playerId));
    }

    private record RequestKey(UUID playerId, Class<?> requestType) { }
}
