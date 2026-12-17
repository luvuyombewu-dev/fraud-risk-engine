package za.co.fraudrisk.investigation.api;

import java.time.Instant;
import java.util.UUID;

import za.co.fraudrisk.investigation.domain.InvestigationCase;
import za.co.fraudrisk.investigation.domain.InvestigationCaseSource;
import za.co.fraudrisk.investigation.domain.InvestigationCaseStatus;
import za.co.fraudrisk.investigation.domain.InvestigationResolution;
import za.co.fraudrisk.risk.domain.RiskDecision;
import za.co.fraudrisk.transaction.domain.Transaction;

public record InvestigationCaseSummaryResponse(
        UUID investigationCaseId,
        UUID riskDecisionId,
        UUID transactionId,
        String riskOutcome,
        int riskScore,
        UUID ruleSetVersionId,
        int ruleSetVersionNumber,
        InvestigationCaseSource source,
        InvestigationCaseStatus status,
        String assignedTo,
        InvestigationResolution resolution,
        Instant createdAt,
        Instant updatedAt,
        Instant resolvedAt
) {

    public static InvestigationCaseSummaryResponse from(
            InvestigationCase investigationCase) {

        RiskDecision decision = investigationCase.getRiskDecision();
        Transaction transaction = decision.getTransaction();

        return new InvestigationCaseSummaryResponse(
                investigationCase.getInvestigationCaseId(),
                decision.getRiskDecisionId(),
                transaction.getTransactionId(),
                decision.getOutcome().name(),
                decision.getRiskScore(),
                decision.getRuleSetVersion().getRuleSetVersionId(),
                decision.getRuleSetVersion().getVersionNumber(),
                investigationCase.getSource(),
                investigationCase.getStatus(),
                investigationCase.getAssignedTo(),
                investigationCase.getResolution(),
                investigationCase.getCreatedAt(),
                investigationCase.getUpdatedAt(),
                investigationCase.getResolvedAt()
        );
    }
}
