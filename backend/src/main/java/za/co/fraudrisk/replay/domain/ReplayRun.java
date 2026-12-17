package za.co.fraudrisk.replay.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "replay_runs")
public class ReplayRun {

    @Id
    @Column(name = "replay_run_id", nullable = false, updatable = false)
    private UUID replayRunId;

    @Column(name = "rule_set_version_id", nullable = false, updatable = false)
    private UUID ruleSetVersionId;

    @Column(name = "from_occurred_at", nullable = false, updatable = false)
    private Instant fromOccurredAt;

    @Column(name = "through_occurred_at", nullable = false, updatable = false)
    private Instant throughOccurredAt;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "transactions_scanned", nullable = false)
    private int transactionsScanned;

    @Column(name = "pass_count", nullable = false)
    private int passCount;

    @Column(name = "review_count", nullable = false)
    private int reviewCount;

    @Column(name = "block_count", nullable = false)
    private int blockCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected ReplayRun() {
        // Required by JPA.
    }

    public ReplayRun(UUID ruleSetVersionId, Instant fromOccurredAt,
            Instant throughOccurredAt, Instant createdAt) {
        this.replayRunId = UUID.randomUUID();
        this.ruleSetVersionId = Objects.requireNonNull(
                ruleSetVersionId, "Rule-set version ID is required.");
        this.fromOccurredAt = Objects.requireNonNull(
                fromOccurredAt, "Replay start time is required.");
        this.throughOccurredAt = Objects.requireNonNull(
                throughOccurredAt, "Replay end time is required.");
        this.createdAt = Objects.requireNonNull(createdAt, "Creation time is required.");
        this.status = "RUNNING";
    }

    public void complete(int transactionsScanned, int passCount,
            int reviewCount, int blockCount, Instant completedAt) {
        if (!"RUNNING".equals(status)) {
            throw new IllegalStateException("Only a running replay can be completed.");
        }
        if (transactionsScanned < 0 || passCount < 0 || reviewCount < 0 || blockCount < 0
                || passCount + reviewCount + blockCount != transactionsScanned) {
            throw new IllegalArgumentException("Replay totals are inconsistent.");
        }
        this.transactionsScanned = transactionsScanned;
        this.passCount = passCount;
        this.reviewCount = reviewCount;
        this.blockCount = blockCount;
        this.completedAt = Objects.requireNonNull(
                completedAt, "Completion time is required.");
        this.status = "COMPLETED";
    }

    public UUID getReplayRunId() { return replayRunId; }
    public UUID getRuleSetVersionId() { return ruleSetVersionId; }
    public Instant getFromOccurredAt() { return fromOccurredAt; }
    public Instant getThroughOccurredAt() { return throughOccurredAt; }
    public String getStatus() { return status; }
    public int getTransactionsScanned() { return transactionsScanned; }
    public int getPassCount() { return passCount; }
    public int getReviewCount() { return reviewCount; }
    public int getBlockCount() { return blockCount; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCompletedAt() { return completedAt; }
}
