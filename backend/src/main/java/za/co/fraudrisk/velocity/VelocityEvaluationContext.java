package za.co.fraudrisk.velocity;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

public record VelocityEvaluationContext(Map<VelocityMetricKey, BigDecimal> values) {

    public VelocityEvaluationContext {
        values = Map.copyOf(values);
    }

    public static VelocityEvaluationContext empty() {
        return new VelocityEvaluationContext(Map.of());
    }

    public Optional<BigDecimal> valueFor(VelocityMetricKey key) {
        return Optional.ofNullable(values.get(key));
    }
}
