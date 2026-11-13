package za.co.fraudrisk.risk.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "rule_set_versions")
public class RuleSetVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "rule_set_version_id", nullable = false, updatable = false)
    private UUID ruleSetVersionId;

    @Column(name = "version_number", nullable = false, unique = true)
    private Integer versionNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private RuleSetStatus status;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @Column(name = "created_by", nullable = false, length = 100)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    protected RuleSetVersion() {
        // Required by JPA.
    }

    public RuleSetVersion(
            int versionNumber,
            String description,
            String createdBy) {

        if (versionNumber <= 0) {
            throw new IllegalArgumentException(
                    "Version number must be greater than zero.");
        }

        if (createdBy == null || createdBy.isBlank()) {
            throw new IllegalArgumentException(
                    "Created by is required.");
        }

        if (createdBy.length() > 100) {
            throw new IllegalArgumentException(
                    "Created by cannot exceed 100 characters.");
        }

        this.versionNumber = versionNumber;
        this.description = description;
        this.createdBy = createdBy;
        this.status = RuleSetStatus.DRAFT;
        this.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public void publish() {

        if (status != RuleSetStatus.DRAFT) {
            throw new IllegalStateException(
                    "Only draft rule sets can be published.");
        }

        status = RuleSetStatus.PUBLISHED;
        publishedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public void retire() {

        if (status != RuleSetStatus.PUBLISHED) {
            throw new IllegalStateException(
                    "Only published rule sets can be retired.");
        }

        status = RuleSetStatus.RETIRED;
    }

    public UUID getRuleSetVersionId() {
        return ruleSetVersionId;
    }

    public Integer getVersionNumber() {
        return versionNumber;
    }

    public RuleSetStatus getStatus() {
        return status;
    }

    public String getDescription() {
        return description;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }
}
