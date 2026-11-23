package za.co.fraudrisk.risk.application;

import java.util.UUID;

public class RuleSetVersionNotFoundException extends RuntimeException {

    public RuleSetVersionNotFoundException(UUID ruleSetVersionId) {
        super("Rule-set version not found: " + ruleSetVersionId);
    }
}