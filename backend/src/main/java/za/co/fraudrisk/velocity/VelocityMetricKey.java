package za.co.fraudrisk.velocity;

import java.util.Objects;

public record VelocityMetricKey(VelocityMetric metric, long windowSeconds) {

    public VelocityMetricKey {
        Objects.requireNonNull(metric, "Velocity metric is required.");
        if (windowSeconds < 1) {
            throw new IllegalArgumentException("Velocity window must be positive.");
        }
    }
}
