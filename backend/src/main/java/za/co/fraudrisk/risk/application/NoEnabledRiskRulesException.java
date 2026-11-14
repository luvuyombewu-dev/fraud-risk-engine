package za.co.fraudrisk.risk.application;

public class NoEnabledRiskRulesException extends RuntimeException {

    public NoEnabledRiskRulesException(int versionNumber) {
        super("Published rule set version " + versionNumber
                + " has no enabled risk rules.");
    }
}
