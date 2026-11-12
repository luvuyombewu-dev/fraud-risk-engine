
package za.co.fraudrisk.customer.application;

import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import za.co.fraudrisk.customer.api.CreateCustomerRequest;
import za.co.fraudrisk.customer.api.CustomerResponse;
import za.co.fraudrisk.customer.domain.Customer;
import za.co.fraudrisk.customer.infrastructure.CustomerRepository;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    @Transactional
    public CustomerResponse createCustomer(CreateCustomerRequest request) {

        String reference = request.customerReference().strip();

        if (reference.isEmpty()) {
            throw new IllegalArgumentException(
                    "Customer reference cannot be blank."
            );
        }

        if (customerRepository.existsByCustomerReference(reference)) {
            throw new DuplicateCustomerReferenceException(reference);
        }

        Customer customer = new Customer(reference);

        try {

            Customer savedCustomer = customerRepository.saveAndFlush(customer);

            return CustomerResponse.from(savedCustomer);

        } catch (DataIntegrityViolationException exception) {

            throw new DuplicateCustomerReferenceException(reference);
        }
    }

    @Transactional(readOnly = true)
    public CustomerResponse getCustomer(UUID customerId) {

        return CustomerResponse.from(findCustomer(customerId));
    }

    @Transactional(readOnly = true)
    public Page<CustomerResponse> listCustomers(Pageable pageable) {

        return customerRepository
                .findAll(pageable)
                .map(CustomerResponse::from);
    }

    @Transactional
    public CustomerResponse suspendCustomer(UUID customerId) {

        Customer customer = findCustomer(customerId);

        customer.suspend();

        return CustomerResponse.from(customer);
    }

    @Transactional
    public CustomerResponse closeCustomer(UUID customerId) {

        Customer customer = findCustomer(customerId);

        customer.close();

        return CustomerResponse.from(customer);
    }

    private Customer findCustomer(UUID customerId) {

        return customerRepository.findById(customerId)
                .orElseThrow(
                        () -> new CustomerNotFoundException(customerId)
                );
    }
}
