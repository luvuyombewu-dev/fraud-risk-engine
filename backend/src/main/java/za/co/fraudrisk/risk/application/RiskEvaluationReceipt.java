package za.co.fraudrisk.risk.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import za.co.fraudrisk.risk.domain.RiskOutcome;

public record RiskEvaluationReceipt(
        UUID riskDecisionId,
        UUID transactionId,
        int decisionSequence,
        UUID ruleSetVersionId,
        int ruleSetVersionNumber,
        int riskScore,
        RiskOutcome outcome,
        Instant evaluatedAt,
        List<MatchedRuleReceipt> matchedRules) {

    public RiskEvaluationReceipt {
        matchedRules = List.copyOf(matchedRules);
    }
}
