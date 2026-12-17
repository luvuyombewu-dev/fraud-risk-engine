package za.co.fraudrisk.investigation.application;

import java.util.UUID;

public class InvestigationRiskDecisionNotFoundException extends RuntimeException {

    public InvestigationRiskDecisionNotFoundException(UUID riskDecisionId) {
        super("Risk decision " + riskDecisionId + " was not found.");
    }
}
