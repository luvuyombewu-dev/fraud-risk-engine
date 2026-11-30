package za.co.fraudrisk.risk.application;

public class NoActiveRuleSetException extends RuntimeException {

    public NoActiveRuleSetException() {
        super("No active published rule-set version is configured.");
    }
}
