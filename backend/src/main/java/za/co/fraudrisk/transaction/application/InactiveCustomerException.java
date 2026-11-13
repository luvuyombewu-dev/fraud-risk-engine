package za.co.fraudrisk.transaction.application;

import java.util.UUID;

public class InactiveCustomerException extends IllegalStateException {

    public InactiveCustomerException(UUID customerId) {
        super("Customer is not active and cannot submit transactions: " + customerId);
    }
}