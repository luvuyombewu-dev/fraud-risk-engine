package za.co.fraudrisk.risk.application;

import java.util.List;
import java.util.Objects;

import za.co.fraudrisk.risk.domain.RiskOutcome;

public record RiskEvaluationResult(
        int riskScore,
        RiskOutcome outcome,
        List<RuleMatchResult> matchedRules) {

    public RiskEvaluationResult {

        if (riskScore < 0 || riskScore > 100) {
            throw new IllegalArgumentException(
                    "Risk score must be between 0 and 100.");
        }

        Objects.requireNonNull(outcome, "Risk outcome is required.");
        matchedRules = List.copyOf(
                Objects.requireNonNull(matchedRules, "Matched rules are required."));
    }
}
