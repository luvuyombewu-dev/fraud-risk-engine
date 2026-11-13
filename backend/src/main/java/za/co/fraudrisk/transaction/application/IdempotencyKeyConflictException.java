package za.co.fraudrisk.transaction.application;

public class IdempotencyKeyConflictException extends IllegalStateException {

    public IdempotencyKeyConflictException(String idempotencyKey) {
        super("Idempotency key has already been used with a different transaction payload: "
                + idempotencyKey);
    }
}