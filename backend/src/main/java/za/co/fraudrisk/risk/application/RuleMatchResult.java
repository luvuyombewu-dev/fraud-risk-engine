package za.co.fraudrisk.risk.application;

import java.util.Objects;

import za.co.fraudrisk.risk.domain.RiskRule;

public record RuleMatchResult(
        RiskRule rule,
        int pointsAwarded,
        String explanation) {

    public RuleMatchResult {

        Objects.requireNonNull(rule, "Matched risk rule is required.");

        if (pointsAwarded < 0 || pointsAwarded > 100) {
            throw new IllegalArgumentException(
                    "Points awarded must be between 0 and 100.");
        }

        if (explanation == null || explanation.isBlank()) {
            throw new IllegalArgumentException(
                    "Rule match explanation is required.");
        }
    }
}
