package za.co.fraudrisk.risk.api;

public record RuleSetValidationIssue(
        String ruleCode,
        String code,
        String message
) {
}
