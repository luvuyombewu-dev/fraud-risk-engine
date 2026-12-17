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
import jakarta.persistence.Version;

import za.co.fraudrisk.risk.domain.RiskDecision;

@Entity
@Table(name = "investigation_cases")
public class InvestigationCase {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "investigation_case_id", nullable = false, updatable = false)
    private UUID investigationCaseId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "risk_decision_id", nullable = false, updatable = false)
    private RiskDecision riskDecision;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 16, updatable = false)
    private InvestigationCaseSource source;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private InvestigationCaseStatus status;

    @Column(name = "assigned_to", length = 128)
    private String assignedTo;

    @Enumerated(EnumType.STRING)
    @Column(name = "resolution", length = 32)
    private InvestigationResolution resolution;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Version
    @Column(name = "entity_version", nullable = false)
    private long entityVersion;

    protected InvestigationCase() {
        // Required by JPA.
    }

    public InvestigationCase(
            RiskDecision riskDecision,
            InvestigationCaseSource source) {

        this.riskDecision = Objects.requireNonNull(
                riskDecision,
                "Risk decision is required.");
        this.source = Objects.requireNonNull(
                source,
                "Investigation case source is required.");
        this.status = InvestigationCaseStatus.OPEN;
        this.createdAt = now();
        this.updatedAt = this.createdAt;
    }

    public void assignTo(String assignee) {
        ensureNotResolved();

        if (assignee == null || assignee.isBlank()) {
            throw new IllegalArgumentException("Assignee is required.");
        }

        String normalized = assignee.strip();
        if (normalized.length() > 128) {
            throw new IllegalArgumentException(
                    "Assignee cannot exceed 128 characters.");
        }

        this.assignedTo = normalized;
        this.status = InvestigationCaseStatus.IN_PROGRESS;
        this.updatedAt = now();
    }

    public void recordNote() {
        ensureNotResolved();
        this.updatedAt = now();
    }

    public void resolve(InvestigationResolution resolution) {
        ensureNotResolved();
        this.resolution = Objects.requireNonNull(
                resolution,
                "Investigation resolution is required.");
        this.status = InvestigationCaseStatus.RESOLVED;
        this.resolvedAt = now();
        this.updatedAt = this.resolvedAt;
    }

    private void ensureNotResolved() {
        if (status == InvestigationCaseStatus.RESOLVED) {
            throw new IllegalStateException(
                    "Resolved investigation cases cannot be modified.");
        }
    }

    private Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public UUID getInvestigationCaseId() {
        return investigationCaseId;
    }

    public RiskDecision getRiskDecision() {
        return riskDecision;
    }

    public InvestigationCaseSource getSource() {
        return source;
    }

    public InvestigationCaseStatus getStatus() {
        return status;
    }

    public String getAssignedTo() {
        return assignedTo;
    }

    public InvestigationResolution getResolution() {
        return resolution;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public long getEntityVersion() {
        return entityVersion;
    }
}
