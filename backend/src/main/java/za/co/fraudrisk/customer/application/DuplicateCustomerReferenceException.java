
package za.co.fraudrisk.customer.application;

public class DuplicateCustomerReferenceException extends RuntimeException {

    public DuplicateCustomerReferenceException(String reference) {
        super("Customer reference already exists: " + reference);
    }
}
