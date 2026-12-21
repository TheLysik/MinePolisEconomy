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
    public static final int MAX_MESSAGE_SIZE = 8192;
    private static final int PROTOCOL_VERSION = 1;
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
