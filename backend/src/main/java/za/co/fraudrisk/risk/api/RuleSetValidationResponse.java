package za.co.fraudrisk.risk.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import za.co.fraudrisk.risk.domain.RuleSetStatus;

public record RuleSetValidationResponse(
        UUID ruleSetVersionId,
        int versionNumber,
        RuleSetStatus status,
        boolean valid,
        int totalRules,
        int enabledRules,
        int reviewThreshold,
        int blockThreshold,
        Instant validatedAt,
        List<RuleSetValidationIssue> issues
) {
}
