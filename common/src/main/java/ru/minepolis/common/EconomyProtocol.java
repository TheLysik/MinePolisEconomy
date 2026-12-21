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

    private EconomyProtocol() { }

    public static byte[] encode(EconomyMessage message) {
        if (message == null) throw new IllegalArgumentException("message cannot be null.");
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(bytes)) {
                out.writeByte(PROTOCOL_VERSION);
                if (message instanceof EconomyMessage.RequestBalance) {
                    out.writeByte(REQUEST_BALANCE);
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
                case BALANCE_RESPONSE -> new EconomyMessage.BalanceResponse(
                        parseDecimal(readString(in, 32)), readString(in, 48), readString(in, 12), in.readUnsignedByte());
                case ERROR_RESPONSE -> new EconomyMessage.ErrorResponse(readString(in, 64));
                case REQUEST_HISTORY -> new EconomyMessage.RequestHistory(in.readInt());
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
