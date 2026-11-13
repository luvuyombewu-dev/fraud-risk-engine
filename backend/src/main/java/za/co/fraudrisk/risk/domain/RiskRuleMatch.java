package za.co.fraudrisk.risk.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "risk_rule_matches")
public class RiskRuleMatch {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "risk_rule_match_id", nullable = false, updatable = false)
    private UUID riskRuleMatchId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "risk_decision_id", nullable = false)
    private RiskDecision riskDecision;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "risk_rule_id", nullable = false)
    private RiskRule riskRule;

    @Column(name = "rule_code_snapshot", nullable = false, length = 64)
    private String ruleCodeSnapshot;

    @Column(name = "points_awarded", nullable = false)
    private Integer pointsAwarded;

    @Column(name = "explanation", nullable = false, columnDefinition = "text")
    private String explanation;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected RiskRuleMatch() {
        // Required by JPA.
    }

    public RiskRuleMatch(
            RiskDecision riskDecision,
            RiskRule riskRule,
            int pointsAwarded,
            String explanation) {

        this.riskDecision = Objects.requireNonNull(
                riskDecision,
                "Risk decision is required.");

        this.riskRule = Objects.requireNonNull(
                riskRule,
                "Risk rule is required.");

        if (pointsAwarded < 0 || pointsAwarded > 100) {
            throw new IllegalArgumentException(
                    "Points awarded must be between 0 and 100.");
        }

        if (explanation == null || explanation.isBlank()) {
            throw new IllegalArgumentException(
                    "Rule match explanation is required.");
        }

        this.ruleCodeSnapshot = riskRule.getRuleCode();
        this.pointsAwarded = pointsAwarded;
        this.explanation = explanation;
        this.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public UUID getRiskRuleMatchId() {
        return riskRuleMatchId;
    }

    public RiskDecision getRiskDecision() {
        return riskDecision;
    }

    public RiskRule getRiskRule() {
        return riskRule;
    }

    public String getRuleCodeSnapshot() {
        return ruleCodeSnapshot;
    }

    public Integer getPointsAwarded() {
        return pointsAwarded;
    }

    public String getExplanation() {
        return explanation;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
