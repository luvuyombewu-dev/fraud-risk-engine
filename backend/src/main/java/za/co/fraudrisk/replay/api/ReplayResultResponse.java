package za.co.fraudrisk.replay.api;

import java.time.Instant;
import java.util.UUID;

import tools.jackson.databind.JsonNode;

import za.co.fraudrisk.replay.domain.ReplayResult;

public record ReplayResultResponse(
        UUID replayResultId,
        UUID transactionId,
        UUID originalRiskDecisionId,
        Integer originalRiskScore,
        String originalOutcome,
        int replayRiskScore,
        String replayOutcome,
        JsonNode matchedRules,
        Instant evaluatedAt) {

    public static ReplayResultResponse from(ReplayResult result) {
        return new ReplayResultResponse(
                result.getReplayResultId(),
                result.getTransactionId(),
                result.getOriginalRiskDecisionId(),
                result.getOriginalRiskScore(),
                result.getOriginalOutcome(),
                result.getReplayRiskScore(),
                result.getReplayOutcome(),
                result.getMatchedRules(),
                result.getEvaluatedAt());
    }
}
