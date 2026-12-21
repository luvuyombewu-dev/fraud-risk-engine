package za.co.fraudrisk.investigation.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import za.co.fraudrisk.transaction.domain.Transaction;

public record InvestigationTransactionSnapshotResponse(
        UUID transactionId,
        UUID customerId,
        BigDecimal amount,
        String currency,
        String merchantReference,
        String countryCode,
        String channel,
        Instant occurredAt,
        Instant receivedAt
) {

    public static InvestigationTransactionSnapshotResponse from(
            Transaction transaction) {

        return new InvestigationTransactionSnapshotResponse(
                transaction.getTransactionId(),
                transaction.getCustomer().getCustomerId(),
                transaction.getAmount(),
                transaction.getCurrency(),
                transaction.getMerchantReference(),
                transaction.getCountryCode(),
                transaction.getChannel().name(),
                transaction.getOccurredAt(),
                transaction.getReceivedAt()
        );
    }
}
