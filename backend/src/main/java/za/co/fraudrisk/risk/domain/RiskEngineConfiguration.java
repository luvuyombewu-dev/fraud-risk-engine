package za.co.fraudrisk.risk.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "risk_engine_configuration")
public class RiskEngineConfiguration {

    public static final short CONFIGURATION_ID = 1;

    @Id
    @Column(name = "configuration_id", nullable = false)
    private short configurationId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "active_rule_set_version_id")
    private RuleSetVersion activeRuleSetVersion;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RiskEngineConfiguration() {
        // Created and seeded by Flyway.
    }

    public void activate(RuleSetVersion ruleSetVersion) {

        RuleSetVersion target = Objects.requireNonNull(
                ruleSetVersion,
                "Rule-set version is required."
        );

        if (target.getStatus() != RuleSetStatus.PUBLISHED) {
            throw new IllegalStateException(
                    "Only published rule-set versions can be activated."
            );
        }

        activeRuleSetVersion = target;
        touch();
    }

    public void clearActiveRuleSet() {
        activeRuleSetVersion = null;
        touch();
    }

    public RuleSetVersion getActiveRuleSetVersion() {
        return activeRuleSetVersion;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    private void touch() {
        updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
