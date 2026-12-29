package za.co.fraudrisk.messaging.application;

import java.util.Objects;
import java.util.UUID;

public record TransactionCreatedEvent(
        int schemaVersion,
        UUID eventId,
        UUID transactionId) {

    public static final int CURRENT_SCHEMA_VERSION = 1;
    public static final String TOPIC = "fraud-risk.transaction-created.v1";
    public static final String DEAD_LETTER_TOPIC = TOPIC + ".dlt";
    public static final String EVENT_TYPE = "TRANSACTION_CREATED";

    public TransactionCreatedEvent {
        if (schemaVersion != CURRENT_SCHEMA_VERSION) {
            throw new IllegalArgumentException(
                    "Unsupported transaction event schema version: " + schemaVersion);
        }
        Objects.requireNonNull(eventId, "Event ID is required.");
        Objects.requireNonNull(transactionId, "Transaction ID is required.");
    }

    public static TransactionCreatedEvent create(UUID transactionId) {
        return new TransactionCreatedEvent(
                CURRENT_SCHEMA_VERSION,
                UUID.randomUUID(),
                Objects.requireNonNull(transactionId, "Transaction ID is required."));
    }
}
