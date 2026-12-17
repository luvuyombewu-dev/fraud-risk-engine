package za.co.fraudrisk.messaging.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import tools.jackson.databind.json.JsonMapper;

import za.co.fraudrisk.customer.domain.Customer;
import za.co.fraudrisk.risk.application.RiskEvaluationService;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionChannel;
import za.co.fraudrisk.transaction.infrastructure.TransactionRepository;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransactionCreatedEventConsumerTest {

    @Mock
    private JsonMapper jsonMapper;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private RiskEvaluationService riskEvaluationService;

    @InjectMocks
    private TransactionCreatedEventConsumer consumer;

    @Test
    void evaluatesReceivedTransaction() throws Exception {
        UUID transactionId = UUID.randomUUID();
        TransactionCreatedEvent event = new TransactionCreatedEvent(
                TransactionCreatedEvent.CURRENT_SCHEMA_VERSION,
                UUID.randomUUID(),
                transactionId);
        Transaction transaction = createTransaction();

        when(jsonMapper.readValue(anyString(), eq(TransactionCreatedEvent.class)))
                .thenReturn(event);
        when(transactionRepository.findByIdForUpdate(transactionId))
                .thenReturn(Optional.of(transaction));

        consumer.consume("transaction-created-payload");

        verify(riskEvaluationService).evaluate(transactionId);
    }

    @Test
    void ignoresDuplicateEventForAlreadyEvaluatedTransaction() throws Exception {
        UUID transactionId = UUID.randomUUID();
        TransactionCreatedEvent event = new TransactionCreatedEvent(
                TransactionCreatedEvent.CURRENT_SCHEMA_VERSION,
                UUID.randomUUID(),
                transactionId);
        Transaction transaction = createTransaction();
        transaction.markEvaluated();

        when(jsonMapper.readValue(anyString(), eq(TransactionCreatedEvent.class)))
                .thenReturn(event);
        when(transactionRepository.findByIdForUpdate(transactionId))
                .thenReturn(Optional.of(transaction));

        consumer.consume("transaction-created-payload");

        verify(riskEvaluationService, never()).evaluate(transactionId);
    }

    private Transaction createTransaction() {
        Customer customer = new Customer("KAFKA-CONSUMER-TEST-" + UUID.randomUUID());
        return new Transaction(
                "KAFKA-CONSUMER-IDEMP-" + UUID.randomUUID(),
                "KAFKA-CONSUMER-EXT-" + UUID.randomUUID(),
                customer,
                "TEST-TOKEN-" + UUID.randomUUID(),
                "TEST-DEVICE",
                "TEST-MERCHANT",
                new BigDecimal("125.00"),
                "ZAR",
                "ZA",
                TransactionChannel.CARD,
                Instant.parse("2026-12-01T10:15:30.123456Z"));
    }
}
