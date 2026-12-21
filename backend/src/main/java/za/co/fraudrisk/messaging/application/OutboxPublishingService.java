package za.co.fraudrisk.messaging.application;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import za.co.fraudrisk.messaging.domain.OutboxEvent;
import za.co.fraudrisk.messaging.infrastructure.OutboxEventRepository;

@Service
public class OutboxPublishingService {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublishingService.class);
    private static final int BATCH_SIZE = 25;
    private static final long SEND_TIMEOUT_SECONDS = 10;

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OutboxPublishingService(
            OutboxEventRepository outboxEventRepository,
            KafkaTemplate<String, String> kafkaTemplate) {
        this.outboxEventRepository = outboxEventRepository;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Transactional
    public int publishPendingBatch() {
        List<OutboxEvent> events = outboxEventRepository.lockNextBatch(
                Instant.now(), BATCH_SIZE);

        int publishedCount = 0;
        for (OutboxEvent event : events) {
            try {
                kafkaTemplate.send(
                                TransactionCreatedEvent.TOPIC,
                                event.getAggregateId().toString(),
                                event.getPayload())
                        .get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);

                event.markPublished(Instant.now());
                publishedCount++;
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                recordFailure(event, exception);
                break;
            } catch (Exception exception) {
                recordFailure(event, exception);
            }
        }

        return publishedCount;
    }

    private void recordFailure(OutboxEvent event, Exception exception) {
        int nextAttemptNumber = event.getAttemptCount();
        int exponent = Math.min(nextAttemptNumber, 8);
        long delaySeconds = Math.min(300L, 1L << exponent);
        Instant nextAttemptAt = Instant.now().plusSeconds(delaySeconds);

        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            message = exception.getClass().getSimpleName();
        }

        event.recordFailure(nextAttemptAt, message);
        log.warn(
                "Could not publish outbox event {}. Attempt {} scheduled for {}.",
                event.getEventId(),
                event.getAttemptCount(),
                nextAttemptAt,
                exception);
    }
}
