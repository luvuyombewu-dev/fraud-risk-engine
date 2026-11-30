package za.co.fraudrisk.risk.application;

import za.co.fraudrisk.risk.api.RuleSetValidationResponse;

public class RuleSetValidationFailedException extends RuntimeException {

    private final RuleSetValidationResponse validation;

    public RuleSetValidationFailedException(
            RuleSetValidationResponse validation) {

        super("The rule-set version failed validation and cannot be published or activated.");
        this.validation = validation;
    }

    public RuleSetValidationResponse getValidation() {
        return validation;
    }
}
