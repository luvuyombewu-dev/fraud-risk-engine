package za.co.fraudrisk.messaging.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;

import za.co.fraudrisk.messaging.domain.OutboxEvent;
import za.co.fraudrisk.messaging.infrastructure.OutboxEventRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxPublishingServiceTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    @InjectMocks
    private OutboxPublishingService outboxPublishingService;

    @Test
    void publishesPendingEventAndMarksItPublished() {
        UUID transactionId = UUID.randomUUID();
        OutboxEvent event = new OutboxEvent(
                UUID.randomUUID(),
                "TRANSACTION",
                transactionId,
                TransactionCreatedEvent.EVENT_TYPE,
                "{\"schemaVersion\":1}",
                Instant.now());

        when(outboxEventRepository.lockNextBatch(any(Instant.class), anyInt()))
                .thenReturn(List.of(event));
        when(kafkaTemplate.send(
                TransactionCreatedEvent.TOPIC,
                transactionId.toString(),
                event.getPayload()))
                .thenReturn(CompletableFuture.completedFuture(null));

        int published = outboxPublishingService.publishPendingBatch();

        assertEquals(1, published);
        assertNotNull(event.getPublishedAt());
        assertEquals(0, event.getAttemptCount());
        verify(kafkaTemplate).send(
                TransactionCreatedEvent.TOPIC,
                transactionId.toString(),
                event.getPayload());
    }

    @Test
    void recordsFailureAndLeavesEventPendingWhenKafkaSendFails() {
        UUID transactionId = UUID.randomUUID();
        OutboxEvent event = new OutboxEvent(
                UUID.randomUUID(),
                "TRANSACTION",
                transactionId,
                TransactionCreatedEvent.EVENT_TYPE,
                "{\"schemaVersion\":1}",
                Instant.now());

        when(outboxEventRepository.lockNextBatch(any(Instant.class), anyInt()))
                .thenReturn(List.of(event));
        when(kafkaTemplate.send(
                TransactionCreatedEvent.TOPIC,
                transactionId.toString(),
                event.getPayload()))
                .thenReturn(CompletableFuture.failedFuture(
                        new IllegalStateException("broker unavailable")));

        int published = outboxPublishingService.publishPendingBatch();

        assertEquals(0, published);
        assertEquals(1, event.getAttemptCount());
        assertNotNull(event.getNextAttemptAt());
        assertTrue(event.getLastError().contains("broker unavailable"));
        assertNull(event.getPublishedAt());
    }
}
