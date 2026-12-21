package za.co.fraudrisk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import za.co.fraudrisk.customer.application.CustomerNotFoundException;
import za.co.fraudrisk.customer.domain.Customer;
import za.co.fraudrisk.customer.infrastructure.CustomerRepository;

import za.co.fraudrisk.transaction.application.CreateTransactionCommand;
import za.co.fraudrisk.transaction.application.IdempotencyKeyConflictException;
import za.co.fraudrisk.transaction.application.InactiveCustomerException;
import za.co.fraudrisk.transaction.application.TransactionService;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionChannel;
import za.co.fraudrisk.transaction.domain.TransactionStatus;
import za.co.fraudrisk.transaction.infrastructure.TransactionRepository;
import za.co.fraudrisk.messaging.infrastructure.OutboxEventRepository;
import za.co.fraudrisk.messaging.application.TransactionCreatedEvent;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@Transactional
class TransactionServiceTest {

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Test
    void createsTransactionForActiveCustomer() {

        Customer customer = createActiveCustomer();

        String idempotencyKey = newIdempotencyKey();

        Transaction transaction = transactionService.create(
                idempotencyKey,
                createCommand(customer.getCustomerId(), new BigDecimal("150.2500"))
        );

        assertNotNull(transaction.getTransactionId());
        assertEquals(customer.getCustomerId(),
                transaction.getCustomer().getCustomerId());
        assertEquals(TransactionStatus.RECEIVED, transaction.getStatus());
        assertEquals(new BigDecimal("150.2500"), transaction.getAmount());
        assertEquals("ZAR", transaction.getCurrency());
        assertEquals(1, outboxEventRepository.countByAggregateIdAndEventType(
                transaction.getTransactionId(), TransactionCreatedEvent.EVENT_TYPE));
    }

    @Test
    void returnsExistingTransactionForIdenticalRetry() {

        Customer customer = createActiveCustomer();

        String idempotencyKey = newIdempotencyKey();

        CreateTransactionCommand command =
                createCommand(customer.getCustomerId(), new BigDecimal("250.00"));

        long countBefore = transactionRepository.count();

        Transaction first = transactionService.create(idempotencyKey, command);
        Transaction retry = transactionService.create(idempotencyKey, command);

        assertEquals(first.getTransactionId(), retry.getTransactionId());
        assertEquals(countBefore + 1, transactionRepository.count());
        assertEquals(1, outboxEventRepository.countByAggregateIdAndEventType(
                first.getTransactionId(), TransactionCreatedEvent.EVENT_TYPE));
    }

    @Test
    void rejectsDifferentPayloadUsingSameIdempotencyKey() {

        Customer customer = createActiveCustomer();

        String idempotencyKey = newIdempotencyKey();

        transactionService.create(
                idempotencyKey,
                createCommand(customer.getCustomerId(), new BigDecimal("250.00"))
        );

        CreateTransactionCommand differentCommand =
                createCommand(customer.getCustomerId(), new BigDecimal("500.00"));

        assertThrows(
                IdempotencyKeyConflictException.class,
                () -> transactionService.create(idempotencyKey, differentCommand)
        );
    }

    @Test
    void rejectsTransactionForUnknownCustomer() {

        CreateTransactionCommand command =
                createCommand(UUID.randomUUID(), new BigDecimal("100.00"));

        assertThrows(
                CustomerNotFoundException.class,
                () -> transactionService.create(newIdempotencyKey(), command)
        );
    }

    @Test
    void rejectsTransactionForSuspendedCustomer() {

        Customer customer = createActiveCustomer();

        customer.suspend();
        customerRepository.saveAndFlush(customer);

        CreateTransactionCommand command =
                createCommand(customer.getCustomerId(), new BigDecimal("100.00"));

        assertThrows(
                InactiveCustomerException.class,
                () -> transactionService.create(newIdempotencyKey(), command)
        );
    }

    private Customer createActiveCustomer() {

        Customer customer = new Customer(
                "TXN-TEST-" + UUID.randomUUID()
        );

        return customerRepository.saveAndFlush(customer);
    }

    private String newIdempotencyKey() {
        return "IDEMP-" + UUID.randomUUID();
    }

    private CreateTransactionCommand createCommand(
            UUID customerId,
            BigDecimal amount) {

        return new CreateTransactionCommand(
                customerId,
                "EXT-" + UUID.randomUUID(),
                "TOKEN-" + UUID.randomUUID(),
                "DEVICE-TEST-001",
                "MERCHANT-TEST-001",
                amount,
                "ZAR",
                "ZA",
                TransactionChannel.CARD,
                Instant.parse("2026-11-12T10:15:30.123456Z")
        );
    }
}