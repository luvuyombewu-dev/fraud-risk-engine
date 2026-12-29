package za.co.fraudrisk.velocity;

import java.util.Arrays;
import java.util.Optional;

/** Metrics that can be evaluated from a transaction's recent activity. */
public enum VelocityMetric {

    CUSTOMER_TRANSACTION_COUNT("customerTransactionCount", Scope.CUSTOMER),
    INSTRUMENT_TRANSACTION_COUNT("instrumentTransactionCount", Scope.INSTRUMENT),
    DEVICE_TRANSACTION_COUNT("deviceTransactionCount", Scope.DEVICE),
    CUSTOMER_AMOUNT_RATIO("customerAmountRatio", Scope.CUSTOMER);

    private final String configurationName;
    private final Scope scope;

    VelocityMetric(String configurationName, Scope scope) {
        this.configurationName = configurationName;
        this.scope = scope;
    }

    public String configurationName() {
        return configurationName;
    }

    public Scope scope() {
        return scope;
    }

    public static Optional<VelocityMetric> find(String configurationName) {
        return Arrays.stream(values())
                .filter(metric -> metric.configurationName.equals(configurationName))
                .findFirst();
    }

    public enum Scope {
        CUSTOMER,
        INSTRUMENT,
        DEVICE
    }
}
