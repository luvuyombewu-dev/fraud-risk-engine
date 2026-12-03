package za.co.fraudrisk.risk.application;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;

import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.risk.domain.RuleSetStatus;
import za.co.fraudrisk.risk.domain.RuleSetVersion;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionChannel;
import za.co.fraudrisk.velocity.VelocityEvaluationContext;
import za.co.fraudrisk.velocity.VelocityMetric;

@Component
public class RiskRuleEvaluator {

    private static final long MAX_WINDOW_SECONDS = 2_592_000L;

    private final RiskScoringPolicy scoringPolicy;

    public RiskRuleEvaluator(RiskScoringPolicy scoringPolicy) {
        this.scoringPolicy = Objects.requireNonNull(
                scoringPolicy,
                "Risk scoring policy is required.");
    }

    /**
     * Validates a risk-rule condition without evaluating a transaction.
     *
     * Reuses the same condition parser used during risk evaluation
     * so administrative validation and runtime evaluation remain consistent.
     */
    public void validateCondition(JsonNode configuration, String ruleCode) {
        if (ruleCode == null || ruleCode.isBlank()) {
            throw new IllegalArgumentException(
                    "Rule code is required for condition validation.");
        }

        parseCondition(configuration, ruleCode);
    }

    /**
     * Compatibility overload for callers that evaluate only transaction fields.
     */
    public RiskEvaluationResult evaluate(
            Transaction transaction,
            List<RiskRule> rules) {

        return evaluate(transaction, rules, VelocityEvaluationContext.empty());
    }

    public RiskEvaluationResult evaluate(
            Transaction transaction,
            List<RiskRule> rules,
            VelocityEvaluationContext velocityContext) {

        Objects.requireNonNull(transaction, "Transaction is required.");
        Objects.requireNonNull(rules, "Risk rules are required.");
        Objects.requireNonNull(velocityContext, "Velocity context is required.");

        List<RiskRule> enabledRules = rules.stream()
                .map(rule -> Objects.requireNonNull(
                        rule,
                        "Risk rule collection cannot contain null."))
                .filter(RiskRule::isEnabled)
                .sorted(Comparator.comparing(RiskRule::getRuleCode))
                .toList();

        validateRuleSet(enabledRules);

        List<RuleMatchResult> matches = new ArrayList<>();
        int riskScore = 0;

        for (RiskRule rule : enabledRules) {
            Condition condition = parseCondition(
                    rule.getConditionConfig(),
                    rule.getRuleCode());

            Object actualValue = extractValue(
                    transaction,
                    condition,
                    velocityContext);

            if (matchesCondition(actualValue, condition)) {
                matches.add(new RuleMatchResult(
                        rule,
                        rule.getScore(),
                        createExplanation(condition, actualValue)));

                riskScore = Math.min(100, riskScore + rule.getScore());
            }
        }

        return new RiskEvaluationResult(
                riskScore,
                scoringPolicy.determineOutcome(riskScore),
                matches);
    }

    private void validateRuleSet(List<RiskRule> rules) {
        Integer evaluatedVersion = null;

        for (RiskRule rule : rules) {
            RuleSetVersion version = rule.getRuleSetVersion();

            if (version == null || version.getStatus() != RuleSetStatus.PUBLISHED) {
                throw invalidRule(
                        rule,
                        "Only rules from published rule sets can be evaluated.");
            }

            if (evaluatedVersion == null) {
                evaluatedVersion = version.getVersionNumber();
            } else if (!evaluatedVersion.equals(version.getVersionNumber())) {
                throw invalidRule(
                        rule,
                        "Rules from different rule-set versions cannot be evaluated together.");
            }
        }
    }

    private Condition parseCondition(JsonNode configuration, String ruleCode) {
        if (configuration == null || !configuration.isObject()) {
            throw invalidRule(ruleCode, "Condition must be a JSON object.");
        }

        JsonNode fieldNode = configuration.get("field");
        JsonNode operatorNode = configuration.get("operator");
        JsonNode valueNode = configuration.get("value");

        if (fieldNode == null || !fieldNode.isString()) {
            throw invalidRule(ruleCode, "Condition field must be a string.");
        }
        if (operatorNode == null || !operatorNode.isString()) {
            throw invalidRule(ruleCode, "Condition operator must be a string.");
        }
        if (valueNode == null) {
            throw invalidRule(ruleCode, "Condition value is required.");
        }

        Field field = Field.from(fieldNode.stringValue(), ruleCode);
        Operator operator = Operator.from(operatorNode.stringValue(), ruleCode);
        boolean velocityField = field.velocityMetric() != null;
        long windowSeconds = 0;

        if (velocityField) {
            JsonNode windowNode = configuration.get("windowSeconds");
            if (configuration.size() != 4
                    || windowNode == null
                    || !windowNode.isIntegralNumber()) {
                throw invalidRule(
                        ruleCode,
                        "Velocity conditions require field, operator, value and integer windowSeconds.");
            }

            windowSeconds = windowNode.longValue();
            if (windowSeconds < 1 || windowSeconds > MAX_WINDOW_SECONDS) {
                throw invalidRule(
                        ruleCode,
                        "windowSeconds must be between 1 and 2592000.");
            }
        } else if (configuration.size() != 3 || configuration.has("windowSeconds")) {
            throw invalidRule(
                    ruleCode,
                    "Transaction-field conditions must contain exactly field, operator and value.");
        }

        if (operator.isOrderedComparison()
                && field != Field.AMOUNT
                && !velocityField) {
            throw invalidRule(
                    ruleCode,
                    "GT, GTE, LT and LTE operators are only supported for numeric fields.");
        }

        Object expectedValue;
        if (operator == Operator.IN || operator == Operator.NOT_IN) {
            if (!valueNode.isArray() || valueNode.size() == 0) {
                throw invalidRule(
                        ruleCode,
                        "IN and NOT_IN require a non-empty JSON array.");
            }

            List<Object> values = new ArrayList<>();
            for (JsonNode element : valueNode) {
                values.add(parseScalar(element, field, ruleCode));
            }
            expectedValue = java.util.Collections.unmodifiableList(values);
        } else {
            expectedValue = parseScalar(valueNode, field, ruleCode);
        }

        return new Condition(field, operator, expectedValue, windowSeconds);
    }

    private Object parseScalar(JsonNode value, Field field, String ruleCode) {
        if (value.isNull()) {
            if (field == Field.COUNTRY_CODE || field == Field.MERCHANT_REFERENCE) {
                return null;
            }
            throw invalidRule(
                    ruleCode,
                    "Null is only supported for optional transaction fields.");
        }

        return switch (field) {
            case AMOUNT,
                 CUSTOMER_TRANSACTION_COUNT,
                 INSTRUMENT_TRANSACTION_COUNT,
                 DEVICE_TRANSACTION_COUNT,
                 CUSTOMER_AMOUNT_RATIO -> {
                if (!value.isNumber()) {
                    throw invalidRule(
                            ruleCode,
                            "Numeric conditions must use numeric values.");
                }

                BigDecimal number = value.decimalValue();

                if (field == Field.CUSTOMER_AMOUNT_RATIO && number.signum() <= 0) {
                    throw invalidRule(
                            ruleCode,
                            "customerAmountRatio values must be greater than zero.");
                }

                if (isTransactionCountField(field)) {
                    if (number.signum() < 0) {
                        throw invalidRule(
                                ruleCode,
                                "Velocity count values cannot be negative.");
                    }
                    if (number.stripTrailingZeros().scale() > 0) {
                        throw invalidRule(
                                ruleCode,
                                "Velocity transaction-count thresholds must be whole numbers.");
                    }
                }

                yield number;
            }
            case CURRENCY -> {
                if (!value.isString() || !value.stringValue().matches("[A-Z]{3}")) {
                    throw invalidRule(
                            ruleCode,
                            "Currency conditions require a three-letter uppercase code.");
                }
                yield value.stringValue();
            }
            case COUNTRY_CODE -> {
                if (!value.isString() || !value.stringValue().matches("[A-Z]{2}")) {
                    throw invalidRule(
                            ruleCode,
                            "Country conditions require a two-letter uppercase code.");
                }
                yield value.stringValue();
            }
            case CHANNEL -> {
                if (!value.isString()) {
                    throw invalidRule(
                            ruleCode,
                            "Channel conditions must use a string value.");
                }
                try {
                    yield TransactionChannel.valueOf(value.stringValue()).name();
                } catch (IllegalArgumentException exception) {
                    throw invalidRule(
                            ruleCode,
                            "Unsupported transaction channel: " + value.stringValue());
                }
            }
            case MERCHANT_REFERENCE -> {
                if (!value.isString() || value.stringValue().length() > 100) {
                    throw invalidRule(
                            ruleCode,
                            "Merchant reference conditions require strings of at most 100 characters.");
                }
                yield value.stringValue();
            }
        };
    }

    private boolean isTransactionCountField(Field field) {
        return field == Field.CUSTOMER_TRANSACTION_COUNT
                || field == Field.INSTRUMENT_TRANSACTION_COUNT
                || field == Field.DEVICE_TRANSACTION_COUNT;
    }

    private Object extractValue(
            Transaction transaction,
            Condition condition,
            VelocityEvaluationContext velocityContext) {

        if (condition.field().velocityMetric() != null) {
            return velocityContext.valueFor(new za.co.fraudrisk.velocity.VelocityMetricKey(
                    condition.field().velocityMetric(),
                    condition.windowSeconds())).orElse(null);
        }

        return switch (condition.field()) {
            case AMOUNT -> transaction.getAmount();
            case CURRENCY -> transaction.getCurrency();
            case COUNTRY_CODE -> transaction.getCountryCode();
            case CHANNEL -> transaction.getChannel().name();
            case MERCHANT_REFERENCE -> transaction.getMerchantReference();
            case CUSTOMER_TRANSACTION_COUNT,
                 INSTRUMENT_TRANSACTION_COUNT,
                 DEVICE_TRANSACTION_COUNT,
                 CUSTOMER_AMOUNT_RATIO -> throw new IllegalStateException(
                    "Velocity metrics must be resolved from the evaluation context.");
        };
    }

    private boolean matchesCondition(Object actual, Condition condition) {
        // A velocity metric is unavailable when there is no usable history.
        if (actual == null && condition.field().velocityMetric() != null) {
            return false;
        }

        Object expected = condition.expectedValue();
        return switch (condition.operator()) {
            case GT -> compareNumbers(actual, expected) > 0;
            case GTE -> compareNumbers(actual, expected) >= 0;
            case LT -> compareNumbers(actual, expected) < 0;
            case LTE -> compareNumbers(actual, expected) <= 0;
            case EQ -> valuesEqual(actual, expected);
            case NE -> !valuesEqual(actual, expected);
            case IN -> containsValue((List<?>) expected, actual);
            case NOT_IN -> !containsValue((List<?>) expected, actual);
        };
    }

    private int compareNumbers(Object actual, Object expected) {
        return ((BigDecimal) actual).compareTo((BigDecimal) expected);
    }

    private boolean containsValue(List<?> expectedValues, Object actual) {
        return expectedValues.stream().anyMatch(expected -> valuesEqual(actual, expected));
    }

    private boolean valuesEqual(Object actual, Object expected) {
        if (actual instanceof BigDecimal actualNumber
                && expected instanceof BigDecimal expectedNumber) {
            return actualNumber.compareTo(expectedNumber) == 0;
        }
        return Objects.equals(actual, expected);
    }

    private String createExplanation(Condition condition, Object actualValue) {
        String explanation = "Matched condition: "
                + condition.field().configurationName();

        if (condition.field().velocityMetric() != null) {
            explanation += " observed " + formatValue(actualValue);
        }

        explanation += " "
                + condition.operator().name()
                + " "
                + formatValue(condition.expectedValue());

        if (condition.field().velocityMetric() != null) {
            explanation += " within the previous " + condition.windowSeconds() + " seconds";
        }

        return explanation + ".";
    }

    private String formatValue(Object value) {
        if (value instanceof BigDecimal number) {
            return number.stripTrailingZeros().toPlainString();
        }
        if (value instanceof String text) {
            return "'" + text.replace("'", "''") + "'";
        }
        if (value instanceof List<?> values) {
            return values.stream()
                    .map(this::formatValue)
                    .collect(Collectors.joining(", ", "[", "]"));
        }
        return String.valueOf(value);
    }

    private InvalidRiskRuleException invalidRule(RiskRule rule, String reason) {
        return invalidRule(rule.getRuleCode(), reason);
    }

    private InvalidRiskRuleException invalidRule(String ruleCode, String reason) {
        return new InvalidRiskRuleException(
                "Invalid risk rule " + ruleCode + ": " + reason);
    }

    private record Condition(
            Field field,
            Operator operator,
            Object expectedValue,
            long windowSeconds) {
    }

    private enum Field {
        AMOUNT("amount", null),
        CURRENCY("currency", null),
        COUNTRY_CODE("countryCode", null),
        CHANNEL("channel", null),
        MERCHANT_REFERENCE("merchantReference", null),
        CUSTOMER_TRANSACTION_COUNT(
                "customerTransactionCount", VelocityMetric.CUSTOMER_TRANSACTION_COUNT),
        INSTRUMENT_TRANSACTION_COUNT(
                "instrumentTransactionCount", VelocityMetric.INSTRUMENT_TRANSACTION_COUNT),
        DEVICE_TRANSACTION_COUNT(
                "deviceTransactionCount", VelocityMetric.DEVICE_TRANSACTION_COUNT),
        CUSTOMER_AMOUNT_RATIO(
                "customerAmountRatio", VelocityMetric.CUSTOMER_AMOUNT_RATIO);

        private final String configurationName;
        private final VelocityMetric velocityMetric;

        Field(String configurationName, VelocityMetric velocityMetric) {
            this.configurationName = configurationName;
            this.velocityMetric = velocityMetric;
        }

        String configurationName() {
            return configurationName;
        }

        VelocityMetric velocityMetric() {
            return velocityMetric;
        }

        static Field from(String value, String ruleCode) {
            for (Field field : values()) {
                if (field.configurationName.equals(value)) {
                    return field;
                }
            }
            throw new InvalidRiskRuleException(
                    "Invalid risk rule " + ruleCode
                            + ": Unsupported transaction field " + value + ".");
        }
    }

    private enum Operator {
        GT,
        GTE,
        LT,
        LTE,
        EQ,
        NE,
        IN,
        NOT_IN;

        boolean isOrderedComparison() {
            return this == GT || this == GTE || this == LT || this == LTE;
        }

        static Operator from(String value, String ruleCode) {
            try {
                return Operator.valueOf(value);
            } catch (IllegalArgumentException exception) {
                throw new InvalidRiskRuleException(
                        "Invalid risk rule " + ruleCode
                                + ": Unsupported operator " + value + ".");
            }
        }
    }
}
