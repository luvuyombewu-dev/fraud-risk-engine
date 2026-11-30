package za.co.fraudrisk.risk.api;

import java.time.Instant;
import java.util.UUID;

import tools.jackson.databind.JsonNode;

import za.co.fraudrisk.risk.domain.RiskRule;

public record RiskRuleResponse(
        UUID riskRuleId,
        UUID ruleSetVersionId,
        String ruleCode,
        String name,
        String description,
        JsonNode conditionConfig,
        Integer score,
        boolean enabled,
        Instant createdAt
) {

    public static RiskRuleResponse from(RiskRule rule) {

        return new RiskRuleResponse(
                rule.getRiskRuleId(),
                rule.getRuleSetVersion().getRuleSetVersionId(),
                rule.getRuleCode(),
                rule.getName(),
                rule.getDescription(),
                rule.getConditionConfig(),
                rule.getScore(),
                rule.isEnabled(),
                rule.getCreatedAt()
        );
    }
}