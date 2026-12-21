package za.co.fraudrisk.investigation.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "investigation_case_events")
public class InvestigationCaseEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "investigation_case_event_id", nullable = false, updatable = false)
    private UUID investigationCaseEventId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "investigation_case_id", nullable = false, updatable = false)
    private InvestigationCase investigationCase;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 20, updatable = false)
    private InvestigationEventType eventType;

    @Column(name = "actor", nullable = false, length = 128, updatable = false)
    private String actor;

    @Column(name = "description", nullable = false, columnDefinition = "text", updatable = false)
    private String description;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected InvestigationCaseEvent() {
        // Required by JPA.
    }

    public InvestigationCaseEvent(
            InvestigationCase investigationCase,
            InvestigationEventType eventType,
            String actor,
            String description) {

        this.investigationCase = Objects.requireNonNull(
                investigationCase,
                "Investigation case is required.");
        this.eventType = Objects.requireNonNull(
                eventType,
                "Investigation event type is required.");
        this.actor = requireText(actor, "Event actor", 128);
        this.description = requireText(description, "Event description", 4000);
        this.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    private String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required.");
        }

        String normalized = value.strip();
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(
                    field + " cannot exceed " + maxLength + " characters.");
        }
        return normalized;
    }

    public UUID getInvestigationCaseEventId() {
        return investigationCaseEventId;
    }

    public InvestigationCase getInvestigationCase() {
        return investigationCase;
    }

    public InvestigationEventType getEventType() {
        return eventType;
    }

    public String getActor() {
        return actor;
    }

    public String getDescription() {
        return description;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
