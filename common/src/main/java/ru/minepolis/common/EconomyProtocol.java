package ru.minepolis.common;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

/**
 * Small bounded binary protocol shared by the Paper plugin and NeoForge client.
 * Minecraft transport identifiers are separate for each direction; the binary
 * message body remains versioned independently.
 */
public final class EconomyProtocol {

    public static final String REQUEST_CHANNEL = "minepolis:economy_request";
    public static final String RESPONSE_CHANNEL = "minepolis:economy_response";
    public static final int MAX_MESSAGE_SIZE = 512;
    private static final int PROTOCOL_VERSION = 1;

    private static final int REQUEST_BALANCE = 1;
    private static final int BALANCE_RESPONSE = 2;
    private static final int ERROR_RESPONSE = 3;

    private EconomyProtocol() {
    }

    public static byte[] encode(EconomyMessage message) {
        if (message == null) {
            throw new IllegalArgumentException("message cannot be null.");
        }

        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(bytes)) {
                output.writeByte(PROTOCOL_VERSION);

                if (message instanceof EconomyMessage.RequestBalance) {
                    output.writeByte(REQUEST_BALANCE);
                } else if (message instanceof EconomyMessage.BalanceResponse response) {
                    output.writeByte(BALANCE_RESPONSE);
                    writeString(output, response.balance().toPlainString(), 32);
                    writeString(output, response.currencyName(), 48);
                    writeString(output, response.currencySymbol(), 12);
                    output.writeByte(response.decimalPlaces());
                } else if (message instanceof EconomyMessage.ErrorResponse response) {
                    output.writeByte(ERROR_RESPONSE);
                    writeString(output, response.code(), 64);
                } else {
                    throw new IllegalArgumentException("Unsupported economy message type.");
                }
            }

            byte[] encoded = bytes.toByteArray();
            if (encoded.length > MAX_MESSAGE_SIZE) {
                throw new IllegalArgumentException("Encoded message is too large.");
            }
            return encoded;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not encode economy message.", exception);
        }
    }

    public static EconomyMessage decode(byte[] encoded) {
        if (encoded == null || encoded.length < 2 || encoded.length > MAX_MESSAGE_SIZE) {
            throw new IllegalArgumentException("Invalid economy message size.");
        }

        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            int version = input.readUnsignedByte();
            if (version != PROTOCOL_VERSION) {
                throw new IllegalArgumentException("Unsupported economy protocol version.");
            }

            int type = input.readUnsignedByte();
            EconomyMessage message = switch (type) {
                case REQUEST_BALANCE -> new EconomyMessage.RequestBalance();
                case BALANCE_RESPONSE -> new EconomyMessage.BalanceResponse(
                        parseBalance(readString(input, 32)),
                        readString(input, 48),
                        readString(input, 12),
                        input.readUnsignedByte()
                );
                case ERROR_RESPONSE -> new EconomyMessage.ErrorResponse(readString(input, 64));
                default -> throw new IllegalArgumentException("Unknown economy message type.");
            };

            if (input.available() != 0) {
                throw new IllegalArgumentException("Economy message contains trailing data.");
            }
            return message;
        } catch (IOException exception) {
            throw new IllegalArgumentException("Malformed economy message.", exception);
        }
    }

    private static BigDecimal parseBalance(String value) {
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Invalid balance value.", exception);
        }
    }

    private static void writeString(DataOutputStream output, String value, int maxBytes)
            throws IOException {
        byte[] encoded = value.getBytes(StandardCharsets.UTF_8);
        if (encoded.length == 0 || encoded.length > maxBytes) {
            throw new IllegalArgumentException("Protocol string has an invalid length.");
        }
        output.writeShort(encoded.length);
        output.write(encoded);
    }

    private static String readString(DataInputStream input, int maxBytes) throws IOException {
        int length = input.readUnsignedShort();
        if (length == 0 || length > maxBytes) {
            throw new IllegalArgumentException("Protocol string has an invalid length.");
        }
        byte[] encoded = new byte[length];
        input.readFully(encoded);
        return new String(encoded, StandardCharsets.UTF_8);
    }
}
