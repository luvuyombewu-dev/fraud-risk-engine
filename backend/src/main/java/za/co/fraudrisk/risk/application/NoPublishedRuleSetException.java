package za.co.fraudrisk.risk.application;

public class NoPublishedRuleSetException extends RuntimeException {

    public NoPublishedRuleSetException() {
        super("No published risk rule set is available.");
    }
}
