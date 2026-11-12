package za.co.fraudrisk;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import za.co.fraudrisk.customer.domain.Customer;
import za.co.fraudrisk.customer.domain.CustomerStatus;
import za.co.fraudrisk.customer.infrastructure.CustomerRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class CustomerPersistenceTest {

    @Autowired
    private CustomerRepository customerRepository;

    @Test
    @Transactional
    void shouldPersistAndReadCustomer() {

        String reference = "TEST-" + UUID.randomUUID();

        Customer customer = new Customer(reference);

        Customer saved = customerRepository.saveAndFlush(customer);

        assertNotNull(saved.getCustomerId());

        Customer retrieved = customerRepository
                .findByCustomerReference(reference)
                .orElseThrow();

        assertEquals(saved.getCustomerId(), retrieved.getCustomerId());

        assertEquals(
                CustomerStatus.ACTIVE,
                retrieved.getStatus()
        );
    }
}
