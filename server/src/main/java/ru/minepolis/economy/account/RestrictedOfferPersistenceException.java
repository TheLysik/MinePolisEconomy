package ru.minepolis.economy.account;

/** Raised when a restricted-offer database operation cannot be completed. */
public final class RestrictedOfferPersistenceException extends RuntimeException {
    public RestrictedOfferPersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
