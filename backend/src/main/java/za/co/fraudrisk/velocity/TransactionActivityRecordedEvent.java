package za.co.fraudrisk.velocity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import za.co.fraudrisk.transaction.domain.Transaction;

/** Published after a new transaction has been persisted. */
public record TransactionActivityRecordedEvent(
        UUID transactionId,
        UUID customerId,
        String instrumentToken,
        String deviceFingerprint,
        BigDecimal amount,
        String currency,
        Instant occurredAt) {

    public TransactionActivityRecordedEvent {
        Objects.requireNonNull(transactionId, "Transaction ID is required.");
        Objects.requireNonNull(customerId, "Customer ID is required.");
        Objects.requireNonNull(instrumentToken, "Instrument token is required.");
        Objects.requireNonNull(amount, "Transaction amount is required.");
        Objects.requireNonNull(currency, "Transaction currency is required.");
        Objects.requireNonNull(occurredAt, "Transaction time is required.");
    }

    public static TransactionActivityRecordedEvent from(Transaction transaction) {
        return new TransactionActivityRecordedEvent(
                transaction.getTransactionId(),
                transaction.getCustomer().getCustomerId(),
                transaction.getInstrumentToken(),
                transaction.getDeviceFingerprint(),
                transaction.getAmount(),
                transaction.getCurrency(),
                transaction.getOccurredAt()
        );
    }
}
