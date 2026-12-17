package za.co.fraudrisk.investigation.application;

import java.util.UUID;

public class InvestigationCaseNotFoundException extends RuntimeException {

    public InvestigationCaseNotFoundException(UUID caseId) {
        super("Investigation case " + caseId + " was not found.");
    }
}
