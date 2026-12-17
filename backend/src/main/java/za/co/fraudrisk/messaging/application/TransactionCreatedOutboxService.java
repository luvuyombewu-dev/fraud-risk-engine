package za.co.fraudrisk.messaging.application;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

import za.co.fraudrisk.messaging.domain.OutboxEvent;
import za.co.fraudrisk.messaging.infrastructure.OutboxEventRepository;
import za.co.fraudrisk.transaction.domain.Transaction;

@Service
public class TransactionCreatedOutboxService {

    private final OutboxEventRepository outboxEventRepository;
    private final JsonMapper jsonMapper;

    public TransactionCreatedOutboxService(
            OutboxEventRepository outboxEventRepository,
            JsonMapper jsonMapper) {
        this.outboxEventRepository = outboxEventRepository;
        this.jsonMapper = jsonMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(Transaction transaction) {
        TransactionCreatedEvent event = TransactionCreatedEvent.create(
                transaction.getTransactionId());

        String payload;
        try {
            payload = jsonMapper.writeValueAsString(event);
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Could not serialize transaction-created event.", exception);
        }

        outboxEventRepository.save(new OutboxEvent(
                event.eventId(),
                "TRANSACTION",
                transaction.getTransactionId(),
                TransactionCreatedEvent.EVENT_TYPE,
                payload,
                Instant.now()));
    }
}
