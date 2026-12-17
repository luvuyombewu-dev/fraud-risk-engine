package za.co.fraudrisk.messaging.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "outbox_events")
public class OutboxEvent {

    @Id
    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "aggregate_type", nullable = false, length = 64)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false)
    private UUID aggregateId;

    @Column(name = "event_type", nullable = false, length = 128)
    private String eventType;

    @Column(name = "payload", nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "last_error", length = 2000)
    private String lastError;

    protected OutboxEvent() {
        // Required by JPA.
    }

    public OutboxEvent(
            UUID eventId,
            String aggregateType,
            UUID aggregateId,
            String eventType,
            String payload,
            Instant createdAt) {

        this.eventId = Objects.requireNonNull(eventId, "Event ID is required.");
        this.aggregateType = requireText(aggregateType, "Aggregate type", 64);
        this.aggregateId = Objects.requireNonNull(aggregateId, "Aggregate ID is required.");
        this.eventType = requireText(eventType, "Event type", 128);
        this.payload = Objects.requireNonNull(payload, "Event payload is required.");
        this.createdAt = Objects.requireNonNull(createdAt, "Creation time is required.");
        this.nextAttemptAt = createdAt;
        this.attemptCount = 0;
    }

    public void markPublished(Instant publishedAt) {
        if (this.publishedAt != null) {
            return;
        }
        this.publishedAt = Objects.requireNonNull(publishedAt, "Published time is required.");
        this.lastError = null;
    }

    public void recordFailure(Instant nextAttemptAt, String error) {
        this.attemptCount = Math.addExact(this.attemptCount, 1);
        this.nextAttemptAt = Objects.requireNonNull(
                nextAttemptAt, "Next attempt time is required.");
        this.lastError = truncate(error == null || error.isBlank()
                ? "Kafka publication failed."
                : error, 2000);
    }

    private static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required.");
        }
        if (value.length() > maxLength) {
            throw new IllegalArgumentException(
                    field + " cannot exceed " + maxLength + " characters.");
        }
        return value;
    }

    private static String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getAggregateType() {
        return aggregateType;
    }

    public UUID getAggregateId() {
        return aggregateId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getPayload() {
        return payload;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public String getLastError() {
        return lastError;
    }
}
