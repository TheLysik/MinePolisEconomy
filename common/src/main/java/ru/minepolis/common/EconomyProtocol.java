package ru.minepolis.common;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/** Bounded binary protocol shared by the Paper plugin and NeoForge client. */
public final class EconomyProtocol {
    public static final String REQUEST_CHANNEL = "minepolis:economy_request";
    public static final String RESPONSE_CHANNEL = "minepolis:economy_response";
    public static final int MAX_MESSAGE_SIZE = 65_536;
    private static final int PROTOCOL_VERSION = 2;
    private static final int REQUEST_BALANCE = 1;
    private static final int BALANCE_RESPONSE = 2;
    private static final int ERROR_RESPONSE = 3;
    private static final int REQUEST_HISTORY = 4;
    private static final int HISTORY_RESPONSE = 5;
    private static final int REQUEST_PLAYERS = 6;
    private static final int PLAYERS_RESPONSE = 7;
    private static final int REQUEST_TRANSFER = 8;
    private static final int TRANSFER_RESPONSE = 9;
    private static final int REQUEST_BANK_BALANCE = 10;
    private static final int BANK_BALANCE_RESPONSE = 11;
    private static final int REQUEST_BANK_OPERATION = 12;
    private static final int BANK_OPERATION_RESPONSE = 13;
    private static final int REQUEST_CONTRACTS = 14;
    private static final int CONTRACTS_RESPONSE = 15;
    private static final int REQUEST_CREATE_CONTRACT = 16;
    private static final int REQUEST_CONTRACT_ACTION = 17;
    private static final int CONTRACT_OPERATION_RESPONSE = 18;
    private static final int REQUEST_METRO = 19;
    private static final int METRO_RESPONSE = 20;
    private static final int REQUEST_COSMETICS = 21;
    private static final int COSMETICS_RESPONSE = 22;
    private static final int REQUEST_COSMETIC_PURCHASE = 23;
    private static final int REQUEST_COSMETIC_EQUIP = 24;
    private static final int REQUEST_COSMETIC_UNEQUIP = 25;
    private static final int COSMETIC_ACTION_RESPONSE = 26;
    private static final int REQUEST_COSMETIC_PLAYERS = 27;
    private static final int COSMETIC_PLAYERS_RESPONSE = 28;
    private static final int REQUEST_RESTRICTED_OFFERS = 29;
    private static final int RESTRICTED_OFFERS_RESPONSE = 30;
    private static final int REQUEST_BUY_RESTRICTED_OFFER = 31;
    private static final int RESTRICTED_OFFER_PURCHASE_RESPONSE = 32;

    private EconomyProtocol() { }

    public static byte[] encode(EconomyMessage message) {
        if (message == null) throw new IllegalArgumentException("message cannot be null.");
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(bytes)) {
                out.writeByte(PROTOCOL_VERSION);
                if (message instanceof EconomyMessage.RequestBalance) {
                    out.writeByte(REQUEST_BALANCE);
                } else if (message instanceof EconomyMessage.RequestBankBalance) {
                    out.writeByte(REQUEST_BANK_BALANCE);
                } else if (message instanceof EconomyMessage.BankBalanceResponse response) {
                    out.writeByte(BANK_BALANCE_RESPONSE);
                    writeString(out, response.balance().toPlainString(), 32);
                } else if (message instanceof EconomyMessage.RequestBankOperation request) {
                    out.writeByte(REQUEST_BANK_OPERATION);
                    out.writeBoolean(request.deposit());
                    writeString(out, request.amount(), 32);
                } else if (message instanceof EconomyMessage.BankOperationResponse response) {
                    out.writeByte(BANK_OPERATION_RESPONSE);
                    writeString(out, response.status(), 32);
                    writeString(out, response.amount(), 32);
                    out.writeBoolean(response.walletBalance() != null);
                    if (response.walletBalance() != null) writeString(out, response.walletBalance().toPlainString(), 32);
                    out.writeBoolean(response.bankBalance() != null);
                    if (response.bankBalance() != null) writeString(out, response.bankBalance().toPlainString(), 32);

                } else if (message instanceof EconomyMessage.RequestContracts request) {
                    out.writeByte(REQUEST_CONTRACTS);
                    out.writeByte(request.filter());
                } else if (message instanceof EconomyMessage.ContractsResponse response) {
                    out.writeByte(CONTRACTS_RESPONSE);
                    out.writeByte(response.filter());
                    out.writeByte(response.entries().size());
                    for (EconomyMessage.ContractEntry entry : response.entries()) {
                        writeUuid(out, entry.id()); writeUuid(out, entry.creatorId());
                        out.writeBoolean(entry.workerId() != null);
                        if (entry.workerId() != null) writeUuid(out, entry.workerId());
                        writeString(out, entry.title(), 320); writeString(out, entry.description(), 500);
                        writeString(out, entry.reward(), 32); writeString(out, entry.status(), 16);
                        writeString(out, entry.creatorName(), 192);
                        out.writeBoolean(entry.workerName() != null);
                        if (entry.workerName() != null) writeString(out, entry.workerName(), 192);
                        out.writeLong(entry.createdAtEpochMilli());
                    }
                } else if (message instanceof EconomyMessage.RequestCreateContract request) {
                    out.writeByte(REQUEST_CREATE_CONTRACT);
                    writeString(out, request.title(), 320); writeString(out, request.description(), 500);
                    writeString(out, request.reward(), 32);
                } else if (message instanceof EconomyMessage.RequestContractAction request) {
                    out.writeByte(REQUEST_CONTRACT_ACTION);
                    writeUuid(out, request.contractId()); writeString(out, request.action(), 16);
                } else if (message instanceof EconomyMessage.ContractOperationResponse response) {
                    out.writeByte(CONTRACT_OPERATION_RESPONSE);
                    writeString(out, response.status(), 32); writeUuid(out, response.contractId());
                } else if (message instanceof EconomyMessage.BalanceResponse response) {
                    out.writeByte(BALANCE_RESPONSE);
                    writeString(out, response.balance().toPlainString(), 32);
                    writeString(out, response.currencyName(), 48);
                    writeString(out, response.currencySymbol(), 12);
                    out.writeByte(response.decimalPlaces());
                } else if (message instanceof EconomyMessage.ErrorResponse response) {
                    out.writeByte(ERROR_RESPONSE);
                    writeString(out, response.code(), 64);
                } else if (message instanceof EconomyMessage.RequestHistory request) {
                    out.writeByte(REQUEST_HISTORY);
                    out.writeInt(request.page());
                } else if (message instanceof EconomyMessage.RequestPlayers) {
                    out.writeByte(REQUEST_PLAYERS);
                } else if (message instanceof EconomyMessage.PlayersResponse response) {
                    out.writeByte(PLAYERS_RESPONSE);
                    out.writeByte(response.players().size());
                    for (EconomyMessage.PlayerEntry player : response.players()) {
                        writeUuid(out, player.playerId());
                        writeString(out, player.name(), 48);
                    }
                } else if (message instanceof EconomyMessage.RequestTransfer request) {
                    out.writeByte(REQUEST_TRANSFER);
                    writeUuid(out, request.recipientId());
                    writeString(out, request.amount(), 32);
                } else if (message instanceof EconomyMessage.TransferResponse response) {
                    out.writeByte(TRANSFER_RESPONSE);
                    writeString(out, response.status(), 32);
                    writeString(out, response.recipientName(), 48);
                    writeString(out, response.amount(), 32);
                } else if (message instanceof EconomyMessage.HistoryResponse response) {
                    out.writeByte(HISTORY_RESPONSE);
                    out.writeInt(response.page());
                    out.writeBoolean(response.hasNext());
                    out.writeByte(response.entries().size());
                    for (EconomyMessage.TransactionEntry entry : response.entries()) {
                        writeString(out, entry.type(), 32);
                        writeString(out, entry.amount(), 32);
                        writeString(out, entry.balanceAfter(), 32);
                        writeString(out, entry.counterpartyName(), 48);
                        writeString(out, entry.reason(), 240);
                        out.writeLong(entry.createdAtEpochMilli());
                    }
                } else if (message instanceof EconomyMessage.RequestCosmeticPlayers) {
                    out.writeByte(REQUEST_COSMETIC_PLAYERS);
                } else if (message instanceof EconomyMessage.CosmeticPlayersResponse response) {
                    out.writeByte(COSMETIC_PLAYERS_RESPONSE);
                    out.writeShort(response.players().size());
                    for (EconomyMessage.CosmeticPlayerEntry player : response.players()) {
                        writeUuid(out, player.playerId()); writeString(out, player.cosmeticId(), 32);
                    }
                } else if (message instanceof EconomyMessage.RequestCosmetics) {
                    out.writeByte(REQUEST_COSMETICS);
                } else if (message instanceof EconomyMessage.CosmeticsResponse response) {
                    out.writeByte(COSMETICS_RESPONSE);
                    out.writeByte(response.items().size());
                    for (EconomyMessage.CosmeticEntry item : response.items()) {
                        writeString(out, item.id(), 32); writeString(out, item.name(), 48);
                        writeString(out, item.description(), 120); writeString(out, item.rarity(), 16);
                        writeString(out, item.type(), 16); writeString(out, item.model(), 32); out.writeInt(item.price());
                    }
                    out.writeByte(response.owned().size());
                    for (String id : response.owned()) writeString(out, id, 32);
                    out.writeBoolean(response.equipped() != null);
                    if (response.equipped() != null) writeString(out, response.equipped(), 32);
                } else if (message instanceof EconomyMessage.RequestCosmeticPurchase request) {
                    out.writeByte(REQUEST_COSMETIC_PURCHASE); writeString(out, request.cosmeticId(), 32);
                } else if (message instanceof EconomyMessage.RequestCosmeticEquip request) {
                    out.writeByte(REQUEST_COSMETIC_EQUIP); writeString(out, request.cosmeticId(), 32);
                } else if (message instanceof EconomyMessage.RequestCosmeticUnequip) {
                    out.writeByte(REQUEST_COSMETIC_UNEQUIP);
                } else if (message instanceof EconomyMessage.CosmeticActionResponse response) {
                    out.writeByte(COSMETIC_ACTION_RESPONSE); writeString(out, response.status(), 32);
                    out.writeBoolean(response.cosmeticId() != null);
                    if (response.cosmeticId() != null) writeString(out, response.cosmeticId(), 32);
                } else if (message instanceof EconomyMessage.RequestMetro) {
                    out.writeByte(REQUEST_METRO);
                } else if (message instanceof EconomyMessage.MetroResponse response) {
                    out.writeByte(METRO_RESPONSE);
                    out.writeByte(response.lines().size());
                    for (EconomyMessage.MetroLineEntry line : response.lines()) {
                        writeString(out, line.id(), 32); writeString(out, line.name(), 96); out.writeInt(line.color());
                        writeString(out, line.orientation(), 16);
                    }
                    out.writeShort(response.stations().size());
                    for (EconomyMessage.MetroStationEntry station : response.stations()) {
                        writeString(out, station.lineId(), 32); writeString(out, station.id(), 32);
                        writeString(out, station.name(), 96); out.writeShort(station.x());
                        out.writeShort(station.y()); out.writeShort(station.position());
                    }
                } else if (message instanceof EconomyMessage.RequestRestrictedOffers) {
                    out.writeByte(REQUEST_RESTRICTED_OFFERS);
                } else if (message instanceof EconomyMessage.RestrictedOffersResponse response) {
                    out.writeByte(RESTRICTED_OFFERS_RESPONSE);
                    out.writeByte(response.entries().size());
                    for (EconomyMessage.RestrictedOfferEntry entry : response.entries()) {
                        writeUuid(out, entry.id());
                        writeString(out, entry.cosmeticId(), 32);
                        writeString(out, entry.title(), 48);
                        writeString(out, entry.description(), 120);
                        writeString(out, entry.rarity(), 16);
                        writeString(out, entry.price(), 32);
                        out.writeInt(entry.totalSupply());
                        out.writeInt(entry.soldCount());
                        writeString(out, entry.status(), 16);
                        out.writeBoolean(entry.cosmeticOwned());
                        out.writeBoolean(entry.ownedSerialNumber() != null);
                        if (entry.ownedSerialNumber() != null) out.writeInt(entry.ownedSerialNumber());
                    }
                } else if (message instanceof EconomyMessage.RequestBuyRestrictedOffer request) {
                    out.writeByte(REQUEST_BUY_RESTRICTED_OFFER);
                    writeUuid(out, request.offerId());
                    writeUuid(out, request.operationId());
                } else if (message instanceof EconomyMessage.RestrictedOfferPurchaseResponse response) {
                    out.writeByte(RESTRICTED_OFFER_PURCHASE_RESPONSE);
                    writeString(out, response.status(), 32);
                    writeUuid(out, response.offerId());
                    out.writeBoolean(response.serialNumber() != null);
                    if (response.serialNumber() != null) out.writeInt(response.serialNumber());
                    out.writeBoolean(response.balance() != null);
                    if (response.balance() != null) writeString(out, response.balance().toPlainString(), 32);
                } else {
                    throw new IllegalArgumentException("Unsupported economy message type.");
                }
            }
            byte[] encoded = bytes.toByteArray();
            if (encoded.length > MAX_MESSAGE_SIZE) throw new IllegalArgumentException("Encoded message is too large.");
            return encoded;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not encode economy message.", exception);
        }
    }

    public static EconomyMessage decode(byte[] encoded) {
        if (encoded == null || encoded.length < 2 || encoded.length > MAX_MESSAGE_SIZE)
            throw new IllegalArgumentException("Invalid economy message size.");
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (in.readUnsignedByte() != PROTOCOL_VERSION) throw new IllegalArgumentException("Unsupported protocol version.");
            int type = in.readUnsignedByte();
            EconomyMessage result = switch (type) {
                case REQUEST_BALANCE -> new EconomyMessage.RequestBalance();
                case REQUEST_COSMETIC_PLAYERS -> new EconomyMessage.RequestCosmeticPlayers();
                case COSMETIC_PLAYERS_RESPONSE -> {
                    int count = in.readUnsignedShort();
                    if (count > 256) throw new IllegalArgumentException("Too many cosmetic players.");
                    ArrayList<EconomyMessage.CosmeticPlayerEntry> players = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) players.add(new EconomyMessage.CosmeticPlayerEntry(readUuid(in), readString(in, 32)));
                    yield new EconomyMessage.CosmeticPlayersResponse(players);
                }
                case REQUEST_COSMETICS -> new EconomyMessage.RequestCosmetics();
                case COSMETICS_RESPONSE -> {
                    int count = in.readUnsignedByte();
                    if (count > 64) throw new IllegalArgumentException("Too many cosmetics.");
                    ArrayList<EconomyMessage.CosmeticEntry> items = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) items.add(new EconomyMessage.CosmeticEntry(
                            readString(in, 32), readString(in, 48), readString(in, 120),
                            readString(in, 16), readString(in, 16), readString(in, 32), in.readInt()));
                    int ownedCount = in.readUnsignedByte();
                    if (ownedCount > 64) throw new IllegalArgumentException("Too many owned cosmetics.");
                    ArrayList<String> owned = new ArrayList<>(ownedCount);
                    for (int i = 0; i < ownedCount; i++) owned.add(readString(in, 32));
                    String equipped = in.readBoolean() ? readString(in, 32) : null;
                    yield new EconomyMessage.CosmeticsResponse(items, owned, equipped);
                }
                case REQUEST_COSMETIC_PURCHASE -> new EconomyMessage.RequestCosmeticPurchase(readString(in, 32));
                case REQUEST_COSMETIC_EQUIP -> new EconomyMessage.RequestCosmeticEquip(readString(in, 32));
                case REQUEST_COSMETIC_UNEQUIP -> new EconomyMessage.RequestCosmeticUnequip();
                case COSMETIC_ACTION_RESPONSE -> new EconomyMessage.CosmeticActionResponse(
                        readString(in, 32), in.readBoolean() ? readString(in, 32) : null);
                case REQUEST_METRO -> new EconomyMessage.RequestMetro();
                case METRO_RESPONSE -> {
                    int lineCount = in.readUnsignedByte();
                    if (lineCount > 32) throw new IllegalArgumentException("Too many metro lines.");
                    ArrayList<EconomyMessage.MetroLineEntry> lines = new ArrayList<>(lineCount);
                    for (int i = 0; i < lineCount; i++)
                        lines.add(new EconomyMessage.MetroLineEntry(readString(in, 32), readString(in, 96),
                                in.readInt(), readString(in, 16)));
                    int stationCount = in.readUnsignedShort();
                    if (stationCount > 256) throw new IllegalArgumentException("Too many metro stations.");
                    ArrayList<EconomyMessage.MetroStationEntry> stations = new ArrayList<>(stationCount);
                    for (int i = 0; i < stationCount; i++)
                        stations.add(new EconomyMessage.MetroStationEntry(readString(in, 32), readString(in, 32),
                                readString(in, 96), in.readUnsignedShort(), in.readUnsignedShort(), in.readUnsignedShort()));
                    yield new EconomyMessage.MetroResponse(lines, stations);
                }
                case REQUEST_RESTRICTED_OFFERS -> new EconomyMessage.RequestRestrictedOffers();
                case RESTRICTED_OFFERS_RESPONSE -> {
                    int count = in.readUnsignedByte();
                    if (count > 20) throw new IllegalArgumentException("Too many restricted offers.");
                    ArrayList<EconomyMessage.RestrictedOfferEntry> entries = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) {
                        java.util.UUID id = readUuid(in);
                        String cosmeticId = readString(in, 32);
                        String title = readString(in, 48);
                        String description = readString(in, 120);
                        String rarity = readString(in, 16);
                        String price = readString(in, 32);
                        int totalSupply = in.readInt();
                        int soldCount = in.readInt();
                        String status = readString(in, 16);
                        boolean cosmeticOwned = in.readBoolean();
                        Integer serial = in.readBoolean() ? in.readInt() : null;
                        entries.add(new EconomyMessage.RestrictedOfferEntry(id, cosmeticId, title,
                                description, rarity, price, totalSupply, soldCount, status, cosmeticOwned, serial));
                    }
                    yield new EconomyMessage.RestrictedOffersResponse(entries);
                }
                case REQUEST_BUY_RESTRICTED_OFFER -> new EconomyMessage.RequestBuyRestrictedOffer(
                        readUuid(in), readUuid(in));
                case RESTRICTED_OFFER_PURCHASE_RESPONSE -> {
                    String status = readString(in, 32);
                    java.util.UUID offerId = readUuid(in);
                    Integer serial = in.readBoolean() ? in.readInt() : null;
                    BigDecimal balance = in.readBoolean() ? parseDecimal(readString(in, 32)) : null;
                    yield new EconomyMessage.RestrictedOfferPurchaseResponse(status, offerId, serial, balance);
                }
                case REQUEST_BANK_BALANCE -> new EconomyMessage.RequestBankBalance();
                case BANK_BALANCE_RESPONSE -> new EconomyMessage.BankBalanceResponse(
                        parseDecimal(readString(in, 32)));
                case REQUEST_BANK_OPERATION -> new EconomyMessage.RequestBankOperation(
                        in.readBoolean(), readString(in, 32));
                case BANK_OPERATION_RESPONSE -> {
                    String status = readString(in, 32);
                    String amount = readString(in, 32);
                    BigDecimal wallet = in.readBoolean() ? parseDecimal(readString(in, 32)) : null;
                    BigDecimal bank = in.readBoolean() ? parseDecimal(readString(in, 32)) : null;
                    yield new EconomyMessage.BankOperationResponse(status, amount, wallet, bank);
                }

                case REQUEST_CONTRACTS -> new EconomyMessage.RequestContracts(in.readUnsignedByte());
                case CONTRACTS_RESPONSE -> {
                    int filter = in.readUnsignedByte();
                    int count = in.readUnsignedByte();
                    if (count > 20) throw new IllegalArgumentException("Too many contracts.");
                    ArrayList<EconomyMessage.ContractEntry> entries = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) {
                        java.util.UUID id = readUuid(in), creator = readUuid(in);
                        java.util.UUID worker = in.readBoolean() ? readUuid(in) : null;
                        String title = readString(in, 320), description = readString(in, 500);
                        String reward = readString(in, 32), status = readString(in, 16);
                        String creatorName = readString(in, 192);
                        String workerName = in.readBoolean() ? readString(in, 192) : null;
                        entries.add(new EconomyMessage.ContractEntry(id, creator, worker, title, description,
                                reward, status, creatorName, workerName, in.readLong()));
                    }
                    yield new EconomyMessage.ContractsResponse(filter, entries);
                }
                case REQUEST_CREATE_CONTRACT -> new EconomyMessage.RequestCreateContract(
                        readString(in, 320), readString(in, 500), readString(in, 32));
                case REQUEST_CONTRACT_ACTION -> new EconomyMessage.RequestContractAction(readUuid(in), readString(in, 16));
                case CONTRACT_OPERATION_RESPONSE -> new EconomyMessage.ContractOperationResponse(readString(in, 32), readUuid(in));
                case BALANCE_RESPONSE -> new EconomyMessage.BalanceResponse(
                        parseDecimal(readString(in, 32)), readString(in, 48), readString(in, 12), in.readUnsignedByte());
                case ERROR_RESPONSE -> new EconomyMessage.ErrorResponse(readString(in, 64));
                case REQUEST_HISTORY -> new EconomyMessage.RequestHistory(in.readInt());
                case REQUEST_PLAYERS -> new EconomyMessage.RequestPlayers();
                case PLAYERS_RESPONSE -> {
                    int count = in.readUnsignedByte();
                    if (count > 50) throw new IllegalArgumentException("Too many online players.");
                    ArrayList<EconomyMessage.PlayerEntry> players = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) players.add(new EconomyMessage.PlayerEntry(
                            readUuid(in), readString(in, 48)));
                    yield new EconomyMessage.PlayersResponse(players);
                }
                case REQUEST_TRANSFER -> new EconomyMessage.RequestTransfer(
                        readUuid(in), readString(in, 32));
                case TRANSFER_RESPONSE -> new EconomyMessage.TransferResponse(
                        readString(in, 32), readString(in, 48), readString(in, 32));
                case HISTORY_RESPONSE -> {
                    int page = in.readInt();
                    boolean hasNext = in.readBoolean();
                    int count = in.readUnsignedByte();
                    if (count > 10) throw new IllegalArgumentException("Too many history entries.");
                    ArrayList<EconomyMessage.TransactionEntry> entries = new ArrayList<>(count);
                    for (int i = 0; i < count; i++) {
                        entries.add(new EconomyMessage.TransactionEntry(
                                readString(in, 32), readString(in, 32), readString(in, 32),
                                readString(in, 48), readString(in, 120), in.readLong()));
                    }
                    yield new EconomyMessage.HistoryResponse(page, hasNext, entries);
                }
                default -> throw new IllegalArgumentException("Unknown economy message type.");
            };
            if (in.available() != 0) throw new IllegalArgumentException("Trailing economy message data.");
            return result;
        } catch (IOException exception) {
            throw new IllegalArgumentException("Malformed economy message.", exception);
        }
    }

    private static void writeUuid(DataOutputStream out, java.util.UUID value) throws IOException {
        out.writeLong(value.getMostSignificantBits());
        out.writeLong(value.getLeastSignificantBits());
    }

    private static java.util.UUID readUuid(DataInputStream in) throws IOException {
        return new java.util.UUID(in.readLong(), in.readLong());
    }

    private static BigDecimal parseDecimal(String value) {
        try { return new BigDecimal(value); }
        catch (NumberFormatException exception) { throw new IllegalArgumentException("Invalid decimal value.", exception); }
    }

    private static void writeString(DataOutputStream out, String value, int maxBytes) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length == 0 || bytes.length > maxBytes) throw new IllegalArgumentException("Invalid protocol string length.");
        out.writeShort(bytes.length);
        out.write(bytes);
    }

    private static String readString(DataInputStream in, int maxBytes) throws IOException {
        int length = in.readUnsignedShort();
        if (length == 0 || length > maxBytes) throw new IllegalArgumentException("Invalid protocol string length.");
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
