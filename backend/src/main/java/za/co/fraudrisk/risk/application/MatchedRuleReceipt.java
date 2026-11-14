package za.co.fraudrisk.risk.application;

public record MatchedRuleReceipt(
        String ruleCode,
        int pointsAwarded,
        String explanation) {
}
