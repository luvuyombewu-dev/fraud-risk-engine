
package za.co.fraudrisk.customer.infrastructure;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import za.co.fraudrisk.customer.domain.Customer;

public interface CustomerRepository
        extends JpaRepository<Customer, UUID> {

    Optional<Customer> findByCustomerReference(
        String customerReference
    );

    boolean existsByCustomerReference(
        String customerReference
    );
}
