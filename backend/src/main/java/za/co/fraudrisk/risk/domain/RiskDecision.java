package za.co.fraudrisk.risk.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

import tools.jackson.databind.JsonNode;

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

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import za.co.fraudrisk.transaction.domain.Transaction;

@Entity
@Table(name = "risk_decisions")
public class RiskDecision {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "risk_decision_id", nullable = false, updatable = false)
    private UUID riskDecisionId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transaction_id", nullable = false)
    private Transaction transaction;

    @Column(name = "decision_sequence", nullable = false)
    private Integer decisionSequence;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rule_set_version_id", nullable = false)
    private RuleSetVersion ruleSetVersion;

    @Column(name = "risk_score", nullable = false)
    private Integer riskScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 10)
    private RiskOutcome outcome;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "explanation", nullable = false, columnDefinition = "jsonb")
    private JsonNode explanation;

    @Column(name = "evaluated_at", nullable = false, updatable = false)
    private Instant evaluatedAt;

    protected RiskDecision() {
        // Required by JPA.
    }

    public RiskDecision(
            Transaction transaction,
            int decisionSequence,
            RuleSetVersion ruleSetVersion,
            int riskScore,
            RiskOutcome outcome,
            JsonNode explanation) {

        this.transaction = Objects.requireNonNull(
                transaction,
                "Transaction is required.");

        this.ruleSetVersion = Objects.requireNonNull(
                ruleSetVersion,
                "Rule set version is required.");

        if (decisionSequence <= 0) {
            throw new IllegalArgumentException(
                    "Decision sequence must be greater than zero.");
        }

        if (riskScore < 0 || riskScore > 100) {
            throw new IllegalArgumentException(
                    "Risk score must be between 0 and 100.");
        }

        this.outcome = Objects.requireNonNull(
                outcome,
                "Risk outcome is required.");

        if (explanation == null || !explanation.isObject()) {
            throw new IllegalArgumentException(
                    "Risk explanation must be a JSON object.");
        }

        if (ruleSetVersion.getStatus() != RuleSetStatus.PUBLISHED) {
            throw new IllegalArgumentException(
                    "Risk decisions require a published rule set.");
        }

        this.decisionSequence = decisionSequence;
        this.riskScore = riskScore;
        this.explanation = explanation.deepCopy();
        this.evaluatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public UUID getRiskDecisionId() {
        return riskDecisionId;
    }

    public Transaction getTransaction() {
        return transaction;
    }

    public Integer getDecisionSequence() {
        return decisionSequence;
    }

    public RuleSetVersion getRuleSetVersion() {
        return ruleSetVersion;
    }

    public Integer getRiskScore() {
        return riskScore;
    }

    public RiskOutcome getOutcome() {
        return outcome;
    }

    public JsonNode getExplanation() {
        return explanation.deepCopy();
    }

    public Instant getEvaluatedAt() {
        return evaluatedAt;
    }
}
