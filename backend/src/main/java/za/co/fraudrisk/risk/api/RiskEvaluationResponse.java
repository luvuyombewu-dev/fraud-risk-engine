package za.co.fraudrisk.risk.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import za.co.fraudrisk.risk.application.MatchedRuleReceipt;
import za.co.fraudrisk.risk.application.RiskEvaluationReceipt;
import za.co.fraudrisk.risk.domain.RiskOutcome;

public record RiskEvaluationResponse(
        UUID riskDecisionId,
        UUID transactionId,
        int decisionSequence,
        UUID ruleSetVersionId,
        int ruleSetVersionNumber,
        int riskScore,
        RiskOutcome outcome,
        Instant evaluatedAt,
        List<MatchedRuleReceipt> matchedRules) {

    public RiskEvaluationResponse {
        matchedRules = List.copyOf(matchedRules);
    }

    public static RiskEvaluationResponse from(
            RiskEvaluationReceipt receipt) {

        return new RiskEvaluationResponse(
                receipt.riskDecisionId(),
                receipt.transactionId(),
                receipt.decisionSequence(),
                receipt.ruleSetVersionId(),
                receipt.ruleSetVersionNumber(),
                receipt.riskScore(),
                receipt.outcome(),
                receipt.evaluatedAt(),
                receipt.matchedRules()
        );
    }
}
