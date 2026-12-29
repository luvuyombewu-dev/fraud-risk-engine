package za.co.fraudrisk.dashboard.api;

import java.time.Instant;

public record DashboardSummaryResponse(
        long totalCustomers,
        long totalTransactions,
        long receivedTransactions,
        long evaluatedTransactions,
        long failedTransactions,
        long totalRiskDecisions,
        long passDecisions,
        long reviewDecisions,
        long blockDecisions,
        Double averageRiskScore,
        long openInvestigations,
        long inProgressInvestigations,
        long resolvedInvestigations,
        long totalReplayRuns,
        long runningReplayRuns,
        long completedReplayRuns,
        Instant generatedAt) {
}
