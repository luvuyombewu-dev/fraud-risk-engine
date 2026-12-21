package za.co.fraudrisk.replay.api;

import java.time.Instant;
import java.util.UUID;

import za.co.fraudrisk.replay.domain.ReplayRun;

public record ReplayRunResponse(
        UUID replayRunId,
        UUID ruleSetVersionId,
        Instant fromOccurredAt,
        Instant throughOccurredAt,
        String status,
        int transactionsScanned,
        int passCount,
        int reviewCount,
        int blockCount,
        Instant createdAt,
        Instant completedAt) {

    public static ReplayRunResponse from(ReplayRun run) {
        return new ReplayRunResponse(
                run.getReplayRunId(),
                run.getRuleSetVersionId(),
                run.getFromOccurredAt(),
                run.getThroughOccurredAt(),
                run.getStatus(),
                run.getTransactionsScanned(),
                run.getPassCount(),
                run.getReviewCount(),
                run.getBlockCount(),
                run.getCreatedAt(),
                run.getCompletedAt());
    }
}
