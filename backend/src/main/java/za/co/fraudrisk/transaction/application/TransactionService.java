package za.co.fraudrisk.transaction.application;

import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import za.co.fraudrisk.customer.application.CustomerNotFoundException;
import za.co.fraudrisk.customer.domain.Customer;
import za.co.fraudrisk.customer.domain.CustomerStatus;
import za.co.fraudrisk.customer.infrastructure.CustomerRepository;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.infrastructure.TransactionRepository;
import za.co.fraudrisk.velocity.TransactionActivityRecordedEvent;
import za.co.fraudrisk.messaging.application.TransactionCreatedOutboxService;

@Service
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final CustomerRepository customerRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionCreatedOutboxService transactionCreatedOutboxService;

    public TransactionService(
            TransactionRepository transactionRepository,
            CustomerRepository customerRepository,
            ApplicationEventPublisher eventPublisher,
            TransactionCreatedOutboxService transactionCreatedOutboxService) {

        this.transactionRepository = transactionRepository;
        this.customerRepository = customerRepository;
        this.eventPublisher = eventPublisher;
        this.transactionCreatedOutboxService = transactionCreatedOutboxService;
    }

    @Transactional
    public Transaction create(
            String idempotencyKey,
            CreateTransactionCommand command) {

        validateIdempotencyKey(idempotencyKey);
        Objects.requireNonNull(command, "Transaction command is required.");

        // A transaction-scoped PostgreSQL advisory lock closes the check-then-
        // insert race for identical idempotency keys across application nodes.
        transactionRepository.lockIdempotencyKey(idempotencyKey);

        var existing = transactionRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            Transaction transaction = existing.get();
            if (!matches(transaction, command)) {
                throw new IdempotencyKeyConflictException(idempotencyKey);
            }
            return transaction;
        }

        Customer customer = customerRepository.findById(command.customerId())
                .orElseThrow(() ->
                        new CustomerNotFoundException(command.customerId()));

        if (customer.getStatus() != CustomerStatus.ACTIVE) {
            throw new InactiveCustomerException(customer.getCustomerId());
        }

        Transaction transaction = new Transaction(
                idempotencyKey,
                command.externalReference(),
                customer,
                command.instrumentToken(),
                command.deviceFingerprint(),
                command.merchantReference(),
                command.amount(),
                command.currency(),
                command.countryCode(),
                command.channel(),
                command.occurredAt()
        );

        Transaction savedTransaction = transactionRepository.saveAndFlush(transaction);
        transactionCreatedOutboxService.enqueue(savedTransaction);
        eventPublisher.publishEvent(
                TransactionActivityRecordedEvent.from(savedTransaction));

        return savedTransaction;
    }

    @Transactional(readOnly = true)
    public Transaction getById(UUID transactionId) {
        return transactionRepository.findById(transactionId)
                .orElseThrow(() ->
                        new TransactionNotFoundException(transactionId));
    }

    private void validateIdempotencyKey(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Idempotency key is required.");
        }
        if (key.length() > 128) {
            throw new IllegalArgumentException(
                    "Idempotency key cannot exceed 128 characters.");
        }
    }

    private boolean matches(
            Transaction existing,
            CreateTransactionCommand command) {

        return existing.getCustomer().getCustomerId()
                    .equals(command.customerId())
                && Objects.equals(
                    existing.getExternalReference(),
                    normalizeOptional(command.externalReference()))
                && existing.getInstrumentToken().equals(command.instrumentToken())
                && Objects.equals(
                    existing.getDeviceFingerprint(),
                    normalizeOptional(command.deviceFingerprint()))
                && Objects.equals(
                    existing.getMerchantReference(),
                    normalizeOptional(command.merchantReference()))
                && command.amount() != null
                && existing.getAmount().compareTo(command.amount()) == 0
                && existing.getCurrency().equals(command.currency())
                && Objects.equals(
                    existing.getCountryCode(),
                    normalizeOptional(command.countryCode()))
                && existing.getChannel() == command.channel()
                && command.occurredAt() != null
                && existing.getOccurredAt().equals(
                    command.occurredAt().truncatedTo(ChronoUnit.MICROS));
    }

    private String normalizeOptional(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
