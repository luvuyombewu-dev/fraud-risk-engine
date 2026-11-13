package za.co.fraudrisk.transaction.application;

import za.co.fraudrisk.transaction.domain.TransactionChannel;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CreateTransactionCommand(
        UUID customerId,
        String externalReference,
        String instrumentToken,
        String deviceFingerprint,
        String merchantReference,
        BigDecimal amount,
        String currency,
        String countryCode,
        TransactionChannel channel,
        Instant occurredAt
) {
}