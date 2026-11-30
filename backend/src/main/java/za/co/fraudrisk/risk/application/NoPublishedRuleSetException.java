package za.co.fraudrisk.risk.application;

public class NoPublishedRuleSetException extends RuntimeException {

    public NoPublishedRuleSetException() {
        super("No active published risk rule set is available.");
    }
}
