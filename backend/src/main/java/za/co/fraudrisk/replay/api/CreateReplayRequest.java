package za.co.fraudrisk.replay.api;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;

public record CreateReplayRequest(
        @NotNull UUID ruleSetVersionId,
        @NotNull Instant fromOccurredAt,
        @NotNull Instant throughOccurredAt) {
}
