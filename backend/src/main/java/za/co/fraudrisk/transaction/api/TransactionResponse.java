package za.co.fraudrisk.transaction.api;

import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionChannel;
import za.co.fraudrisk.transaction.domain.TransactionStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransactionResponse(
        UUID transactionId,
        UUID customerId,
        String idempotencyKey,
        String externalReference,
        BigDecimal amount,
        String currency,
        String countryCode,
        TransactionChannel channel,
        TransactionStatus status,
        Instant occurredAt,
        Instant receivedAt
) {
    public static TransactionResponse from(Transaction transaction) {
        return new TransactionResponse(
                transaction.getTransactionId(),
                transaction.getCustomer().getCustomerId(),
                transaction.getIdempotencyKey(),
                transaction.getExternalReference(),
                transaction.getAmount(),
                transaction.getCurrency(),
                transaction.getCountryCode(),
                transaction.getChannel(),
                transaction.getStatus(),
                transaction.getOccurredAt(),
                transaction.getReceivedAt()
        );
    }
}