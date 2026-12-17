package za.co.fraudrisk.investigation.api;

import za.co.fraudrisk.risk.domain.RiskRuleMatch;

public record InvestigationRuleMatchResponse(
        String ruleCode,
        int pointsAwarded,
        String explanation
) {

    public static InvestigationRuleMatchResponse from(RiskRuleMatch match) {
        return new InvestigationRuleMatchResponse(
                match.getRuleCodeSnapshot(),
                match.getPointsAwarded(),
                match.getExplanation()
        );
    }
}
