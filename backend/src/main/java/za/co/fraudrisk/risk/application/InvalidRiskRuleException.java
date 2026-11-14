package za.co.fraudrisk.risk.application;

public class InvalidRiskRuleException extends RuntimeException {

    public InvalidRiskRuleException(String message) {
        super(message);
    }

    public InvalidRiskRuleException(String message, Throwable cause) {
        super(message, cause);
    }
}
