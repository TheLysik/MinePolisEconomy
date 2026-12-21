package ru.minepolis.economy.network;

import org.junit.jupiter.api.Test;
import ru.minepolis.common.EconomyMessage;
import ru.minepolis.common.EconomyProtocol;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class EconomyProtocolTest {

    @Test
    void requestAndResponseUseDistinctMinecraftChannels() {
        assertNotEquals(EconomyProtocol.REQUEST_CHANNEL, EconomyProtocol.RESPONSE_CHANNEL);
        assertEquals("minepolis:economy_request", EconomyProtocol.REQUEST_CHANNEL);
        assertEquals("minepolis:economy_response", EconomyProtocol.RESPONSE_CHANNEL);
    }

    @Test
    void requestBalanceRoundTrips() {
        byte[] encoded = EconomyProtocol.encode(new EconomyMessage.RequestBalance());
        assertInstanceOf(EconomyMessage.RequestBalance.class, EconomyProtocol.decode(encoded));
    }

    @Test
    void balanceResponseRoundTripsWithoutFloatingPointLoss() {
        EconomyMessage.BalanceResponse expected = new EconomyMessage.BalanceResponse(
                new BigDecimal("123456789.1200"), "Арконы", "✦", 4);

        EconomyMessage decoded = EconomyProtocol.decode(EconomyProtocol.encode(expected));

        assertInstanceOf(EconomyMessage.BalanceResponse.class, decoded);
        EconomyMessage.BalanceResponse actual = (EconomyMessage.BalanceResponse) decoded;
        assertEquals(expected.balance(), actual.balance());
        assertEquals(expected.currencyName(), actual.currencyName());
        assertEquals(expected.currencySymbol(), actual.currencySymbol());
        assertEquals(expected.decimalPlaces(), actual.decimalPlaces());
    }

    @Test
    void errorResponseRoundTrips() {
        EconomyMessage.ErrorResponse expected = new EconomyMessage.ErrorResponse("account_unavailable");
        assertEquals(expected, EconomyProtocol.decode(EconomyProtocol.encode(expected)));
    }

    @Test
    void rejectsUnsupportedProtocolVersion() {
        assertThrows(IllegalArgumentException.class, () -> EconomyProtocol.decode(new byte[]{99, 1}));
    }

    @Test
    void rejectsUnknownMessageType() {
        assertThrows(IllegalArgumentException.class, () -> EconomyProtocol.decode(new byte[]{1, 99}));
    }

    @Test
    void rejectsTrailingBytes() {
        assertThrows(IllegalArgumentException.class, () -> EconomyProtocol.decode(new byte[]{1, 1, 0}));
    }

    @Test
    void rejectsOversizedMessages() {
        assertThrows(IllegalArgumentException.class,
                () -> EconomyProtocol.decode(new byte[EconomyProtocol.MAX_MESSAGE_SIZE + 1]));
    }
}
