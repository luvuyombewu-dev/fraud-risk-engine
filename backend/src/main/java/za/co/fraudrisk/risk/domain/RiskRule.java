package za.co.fraudrisk.risk.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

import tools.jackson.databind.JsonNode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "risk_rules")
public class RiskRule {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "risk_rule_id", nullable = false, updatable = false)
    private UUID riskRuleId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rule_set_version_id", nullable = false)
    private RuleSetVersion ruleSetVersion;

    @Column(name = "rule_code", nullable = false, length = 64)
    private String ruleCode;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "description", columnDefinition = "text")
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "condition_config", nullable = false, columnDefinition = "jsonb")
    private JsonNode conditionConfig;

    @Column(name = "score", nullable = false)
    private Integer score;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected RiskRule() {
        // Required by JPA.
    }

    public RiskRule(
            RuleSetVersion ruleSetVersion,
            String ruleCode,
            String name,
            String description,
            JsonNode conditionConfig,
            int score,
            boolean enabled) {

        this.ruleSetVersion = Objects.requireNonNull(
                ruleSetVersion,
                "Rule set version is required.");

        if (ruleSetVersion.getStatus() != RuleSetStatus.DRAFT) {
            throw new IllegalStateException(
                    "Rules can only be added to draft rule sets.");
        }

        if (ruleCode == null
                || !ruleCode.matches("[A-Z0-9_]{1,64}")) {
            throw new IllegalArgumentException(
                    "Rule code must contain uppercase letters, numbers or underscores.");
        }

        if (name == null || name.isBlank() || name.length() > 120) {
            throw new IllegalArgumentException(
                    "Rule name is required and cannot exceed 120 characters.");
        }

        if (conditionConfig == null || !conditionConfig.isObject()) {
            throw new IllegalArgumentException(
                    "Rule condition configuration must be a JSON object.");
        }

        if (score < 0 || score > 100) {
            throw new IllegalArgumentException(
                    "Rule score must be between 0 and 100.");
        }

        this.ruleCode = ruleCode;
        this.name = name;
        this.description = description;
        this.conditionConfig = conditionConfig.deepCopy();
        this.score = score;
        this.enabled = enabled;
        this.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public void enable() {
        ensureDraftRuleSet();
        enabled = true;
    }

    public void disable() {
        ensureDraftRuleSet();
        enabled = false;
    }

    private void ensureDraftRuleSet() {

        if (ruleSetVersion.getStatus() != RuleSetStatus.DRAFT) {
            throw new IllegalStateException(
                    "Published or retired rule sets cannot be modified.");
        }
    }

    public UUID getRiskRuleId() {
        return riskRuleId;
    }

    public RuleSetVersion getRuleSetVersion() {
        return ruleSetVersion;
    }

    public String getRuleCode() {
        return ruleCode;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public JsonNode getConditionConfig() {
        return conditionConfig.deepCopy();
    }

    public Integer getScore() {
        return score;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
