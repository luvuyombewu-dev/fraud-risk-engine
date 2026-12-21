package za.co.fraudrisk.replay.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import tools.jackson.databind.JsonNode;

import za.co.fraudrisk.risk.domain.RiskDecision;
import za.co.fraudrisk.risk.domain.RiskOutcome;

@Entity
@Table(name = "replay_results")
public class ReplayResult {

    @Id
    @Column(name = "replay_result_id", nullable = false, updatable = false)
    private UUID replayResultId;

    @Column(name = "replay_run_id", nullable = false, updatable = false)
    private UUID replayRunId;

    @Column(name = "transaction_id", nullable = false, updatable = false)
    private UUID transactionId;

    @Column(name = "original_risk_decision_id", updatable = false)
    private UUID originalRiskDecisionId;

    @Column(name = "original_risk_score", updatable = false)
    private Integer originalRiskScore;

    @Column(name = "original_outcome", length = 10, updatable = false)
    private String originalOutcome;

    @Column(name = "replay_risk_score", nullable = false, updatable = false)
    private int replayRiskScore;

    @Column(name = "replay_outcome", nullable = false, length = 10, updatable = false)
    private String replayOutcome;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "matched_rules", nullable = false, columnDefinition = "jsonb", updatable = false)
    private JsonNode matchedRules;

    @Column(name = "evaluated_at", nullable = false, updatable = false)
    private Instant evaluatedAt;

    protected ReplayResult() {
        // Required by JPA.
    }

    public ReplayResult(UUID replayRunId, UUID transactionId, RiskDecision originalDecision,
            int replayRiskScore, RiskOutcome replayOutcome, JsonNode matchedRules,
            Instant evaluatedAt) {
        this.replayResultId = UUID.randomUUID();
        this.replayRunId = Objects.requireNonNull(replayRunId, "Replay run ID is required.");
        this.transactionId = Objects.requireNonNull(transactionId, "Transaction ID is required.");
        if (replayRiskScore < 0 || replayRiskScore > 100) {
            throw new IllegalArgumentException("Replay risk score must be between 0 and 100.");
        }
        this.replayRiskScore = replayRiskScore;
        this.replayOutcome = Objects.requireNonNull(replayOutcome,
                "Replay outcome is required.").name();
        if (matchedRules == null || !matchedRules.isArray()) {
            throw new IllegalArgumentException("Matched rules must be a JSON array.");
        }
        this.matchedRules = matchedRules.deepCopy();
        this.evaluatedAt = Objects.requireNonNull(evaluatedAt, "Evaluation time is required.");
        if (originalDecision != null) {
            this.originalRiskDecisionId = originalDecision.getRiskDecisionId();
            this.originalRiskScore = originalDecision.getRiskScore();
            this.originalOutcome = originalDecision.getOutcome().name();
        }
    }

    public UUID getReplayResultId() { return replayResultId; }
    public UUID getReplayRunId() { return replayRunId; }
    public UUID getTransactionId() { return transactionId; }
    public UUID getOriginalRiskDecisionId() { return originalRiskDecisionId; }
    public Integer getOriginalRiskScore() { return originalRiskScore; }
    public String getOriginalOutcome() { return originalOutcome; }
    public int getReplayRiskScore() { return replayRiskScore; }
    public String getReplayOutcome() { return replayOutcome; }
    public JsonNode getMatchedRules() { return matchedRules.deepCopy(); }
    public Instant getEvaluatedAt() { return evaluatedAt; }
}
