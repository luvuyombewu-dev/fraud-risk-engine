package za.co.fraudrisk.risk.application;

public class DuplicateRiskRuleCodeException extends RuntimeException {

    public DuplicateRiskRuleCodeException(String ruleCode) {
        super("Rule code already exists in this rule-set version: " + ruleCode);
    }
}