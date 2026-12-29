package za.co.fraudrisk.messaging.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

import za.co.fraudrisk.risk.application.RiskEvaluationService;
import za.co.fraudrisk.transaction.application.TransactionNotFoundException;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionStatus;
import za.co.fraudrisk.transaction.infrastructure.TransactionRepository;

@Component
public class TransactionCreatedEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(
            TransactionCreatedEventConsumer.class);

    private final JsonMapper jsonMapper;
    private final TransactionRepository transactionRepository;
    private final RiskEvaluationService riskEvaluationService;

    public TransactionCreatedEventConsumer(
            JsonMapper jsonMapper,
            TransactionRepository transactionRepository,
            RiskEvaluationService riskEvaluationService) {
        this.jsonMapper = jsonMapper;
        this.transactionRepository = transactionRepository;
        this.riskEvaluationService = riskEvaluationService;
    }

    @KafkaListener(
            topics = TransactionCreatedEvent.TOPIC,
            groupId = "${spring.kafka.consumer.group-id}")
    @Transactional
    public void consume(String payload) {
        TransactionCreatedEvent event;
        try {
            event = jsonMapper.readValue(payload, TransactionCreatedEvent.class);
        } catch (Exception exception) {
            throw new IllegalArgumentException(
                    "Transaction-created Kafka message is invalid.", exception);
        }

        Transaction transaction = transactionRepository
                .findByIdForUpdate(event.transactionId())
                .orElseThrow(() -> new TransactionNotFoundException(event.transactionId()));

        if (transaction.getStatus() == TransactionStatus.EVALUATED) {
            log.info(
                    "Ignoring duplicate transaction-created event {} for already evaluated transaction {}.",
                    event.eventId(),
                    event.transactionId());
            return;
        }

        if (transaction.getStatus() == TransactionStatus.FAILED) {
            log.warn(
                    "Ignoring transaction-created event {} for failed transaction {}.",
                    event.eventId(),
                    event.transactionId());
            return;
        }

        riskEvaluationService.evaluate(event.transactionId());
    }
}
