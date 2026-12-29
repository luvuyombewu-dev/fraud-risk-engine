package za.co.fraudrisk.investigation.api;

import java.util.List;

import tools.jackson.databind.JsonNode;

public record InvestigationCaseDetailResponse(
        InvestigationCaseSummaryResponse investigationCase,
        InvestigationTransactionSnapshotResponse transaction,
        JsonNode riskExplanation,
        List<InvestigationRuleMatchResponse> matchedRules,
        List<InvestigationCaseEventResponse> events
) {

    public InvestigationCaseDetailResponse {
        riskExplanation = riskExplanation == null
                ? null
                : riskExplanation.deepCopy();
        matchedRules = List.copyOf(matchedRules);
        events = List.copyOf(events);
    }

    @Override
    public JsonNode riskExplanation() {
        return riskExplanation == null ? null : riskExplanation.deepCopy();
    }
}
