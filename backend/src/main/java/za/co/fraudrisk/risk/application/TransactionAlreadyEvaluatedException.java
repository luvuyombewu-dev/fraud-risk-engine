package za.co.fraudrisk.risk.application;

import java.util.UUID;

import za.co.fraudrisk.transaction.domain.TransactionStatus;

public class TransactionAlreadyEvaluatedException extends RuntimeException {

    public TransactionAlreadyEvaluatedException(
            UUID transactionId,
            TransactionStatus status) {

        super("Transaction " + transactionId
                + " has status " + status
                + " and cannot be evaluated.");
    }
}
