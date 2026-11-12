
package za.co.fraudrisk.customer.api;

import java.time.Instant;
import java.util.UUID;

import za.co.fraudrisk.customer.domain.Customer;
import za.co.fraudrisk.customer.domain.CustomerStatus;

public record CustomerResponse(
        UUID customerId,
        String customerReference,
        CustomerStatus status,
        Instant createdAt
) {

    public static CustomerResponse from(Customer customer) {

        return new CustomerResponse(
                customer.getCustomerId(),
                customer.getCustomerReference(),
                customer.getStatus(),
                customer.getCreatedAt()
        );
    }
}
