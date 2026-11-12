
package za.co.fraudrisk.customer.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "customers")
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Column(
        name = "customer_reference",
        nullable = false,
        unique = true,
        length = 64
    )
    private String customerReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private CustomerStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Customer() {
        // Required by JPA.
    }

    public Customer(String customerReference) {

        if (customerReference == null || customerReference.isBlank()) {
            throw new IllegalArgumentException(
                "Customer reference is required."
            );
        }

        if (customerReference.length() > 64) {
            throw new IllegalArgumentException(
                "Customer reference cannot exceed 64 characters."
            );
        }

        this.customerReference = customerReference;
        this.status = CustomerStatus.ACTIVE;
        this.createdAt = Instant.now();
    }

    public void suspend() {

        if (status != CustomerStatus.ACTIVE) {
            throw new IllegalStateException(
                "Only active customers can be suspended."
            );
        }

        status = CustomerStatus.SUSPENDED;
    }

    public void close() {

        if (status == CustomerStatus.CLOSED) {
            throw new IllegalStateException(
                "Customer is already closed."
            );
        }

        status = CustomerStatus.CLOSED;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public String getCustomerReference() {
        return customerReference;
    }

    public CustomerStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
