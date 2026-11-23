package za.co.fraudrisk.risk.api;

import java.time.Instant;
import java.util.UUID;

import za.co.fraudrisk.risk.domain.RuleSetStatus;
import za.co.fraudrisk.risk.domain.RuleSetVersion;

public record RuleSetVersionResponse(
        UUID ruleSetVersionId,
        int versionNumber,
        RuleSetStatus status,
        String description,
        String createdBy,
        Instant createdAt,
        Instant publishedAt
) {

    public static RuleSetVersionResponse from(RuleSetVersion ruleSet) {

        return new RuleSetVersionResponse(
                ruleSet.getRuleSetVersionId(),
                ruleSet.getVersionNumber(),
                ruleSet.getStatus(),
                ruleSet.getDescription(),
                ruleSet.getCreatedBy(),
                ruleSet.getCreatedAt(),
                ruleSet.getPublishedAt()
        );
    }
}