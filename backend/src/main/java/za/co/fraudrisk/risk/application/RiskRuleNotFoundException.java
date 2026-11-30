package za.co.fraudrisk.risk.application;

import java.util.UUID;

public class RiskRuleNotFoundException extends RuntimeException {

    public RiskRuleNotFoundException(
            UUID ruleSetVersionId,
            UUID riskRuleId) {

        super(
                "Risk rule " + riskRuleId
                        + " was not found in rule-set version "
                        + ruleSetVersionId + "."
        );
    }
}