package za.co.fraudrisk.risk.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import za.co.fraudrisk.customer.domain.Customer;
import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.risk.domain.RuleSetVersion;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionChannel;
import za.co.fraudrisk.velocity.VelocityEvaluationContext;
import za.co.fraudrisk.velocity.VelocityMetric;
import za.co.fraudrisk.velocity.VelocityMetricKey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RiskRuleEvaluatorVelocityTest {

    private final RiskRuleEvaluator evaluator = new RiskRuleEvaluator(
            new RiskScoringPolicy(30, 70));

    @Test
    void matchesCustomerVelocityMetricAndExplainsObservedValueAndWindow() {
        RuleSetVersion ruleSet = draftRuleSet();
        RiskRule rule = velocityRule(
                ruleSet,
                "CUSTOMER_BURST",
                "customerTransactionCount",
                "GTE",
                3,
                300,
                35);
        Transaction transaction = transaction();
        VelocityEvaluationContext context = new VelocityEvaluationContext(Map.of(
                new VelocityMetricKey(VelocityMetric.CUSTOMER_TRANSACTION_COUNT, 300),
                new BigDecimal("4")));

        RiskEvaluationResult result = evaluator.evaluate(
                transaction,
                List.of(rule),
                context);

        assertEquals(35, result.riskScore());
        assertEquals(1, result.matchedRules().size());
        assertTrue(result.matchedRules().get(0).explanation().contains("observed 4"));
        assertTrue(result.matchedRules().get(0).explanation().contains("300 seconds"));
    }

    @Test
    void doesNotMatchAmountRatioWhenNoCustomerHistoryExists() {
        RuleSetVersion ruleSet = draftRuleSet();
        RiskRule rule = velocityRule(
                ruleSet,
                "UNUSUAL_AMOUNT",
                "customerAmountRatio",
                "GT",
                3,
                86_400,
                40);

        RiskEvaluationResult result = evaluator.evaluate(
                transaction(),
                List.of(rule),
                VelocityEvaluationContext.empty());

        assertEquals(0, result.riskScore());
        assertTrue(result.matchedRules().isEmpty());
    }

    @Test
    void matchesCustomerAmountRatioAgainstHistoricalAverageAndExplainsObservedValue() {
        RuleSetVersion ruleSet = draftRuleSet();
        RiskRule rule = velocityRule(
                ruleSet,
                "UNUSUAL_AMOUNT",
                "customerAmountRatio",
                "GT",
                3,
                86_400,
                40);
        VelocityEvaluationContext context = new VelocityEvaluationContext(Map.of(
                new VelocityMetricKey(VelocityMetric.CUSTOMER_AMOUNT_RATIO, 86_400),
                new BigDecimal("3.5")));

        RiskEvaluationResult result = evaluator.evaluate(
                transaction(),
                List.of(rule),
                context);

        assertEquals(40, result.riskScore());
        assertEquals(1, result.matchedRules().size());
        assertTrue(result.matchedRules().get(0).explanation().contains("observed 3.5"));
        assertTrue(result.matchedRules().get(0).explanation().contains("86400 seconds"));
    }

    @Test
    void rejectsVelocityRuleWithoutWindowSeconds() {
        ObjectNode condition = JsonNodeFactory.instance.objectNode();
        condition.put("field", "customerTransactionCount");
        condition.put("operator", "GTE");
        condition.put("value", 5);

        assertThrows(
                InvalidRiskRuleException.class,
                () -> evaluator.validateCondition(condition, "CUSTOMER_BURST"));
    }

    @Test
    void rejectsVelocityWindowLongerThanThirtyDays() {
        ObjectNode condition = JsonNodeFactory.instance.objectNode();
        condition.put("field", "customerTransactionCount");
        condition.put("operator", "GTE");
        condition.put("value", 5);
        condition.put("windowSeconds", 2_592_001);

        assertThrows(
                InvalidRiskRuleException.class,
                () -> evaluator.validateCondition(condition, "CUSTOMER_BURST"));
    }

    @Test
    void rejectsFractionalTransactionCountThresholds() {
        ObjectNode condition = JsonNodeFactory.instance.objectNode();
        condition.put("field", "customerTransactionCount");
        condition.put("operator", "GTE");
        condition.put("value", 2.5);
        condition.put("windowSeconds", 300);

        assertThrows(
                InvalidRiskRuleException.class,
                () -> evaluator.validateCondition(condition, "CUSTOMER_BURST"));
    }

    @Test
    void acceptsWholeNumberTransactionCountThresholdsWithDecimalNotation() {
        ObjectNode condition = JsonNodeFactory.instance.objectNode();
        condition.put("field", "customerTransactionCount");
        condition.put("operator", "GTE");
        condition.put("value", 2.0);
        condition.put("windowSeconds", 300);

        evaluator.validateCondition(condition, "CUSTOMER_BURST");
    }

    private RuleSetVersion draftRuleSet() {
        int versionNumber = UUID.randomUUID().hashCode() & 0x7fffffff;
        return new RuleSetVersion(
                versionNumber == 0 ? 1 : versionNumber,
                "Velocity evaluator test",
                "TEST");
    }

    private RiskRule velocityRule(
            RuleSetVersion version,
            String code,
            String field,
            String operator,
            int threshold,
            long windowSeconds,
            int score) {

        ObjectNode condition = JsonNodeFactory.instance.objectNode();
        condition.put("field", field);
        condition.put("operator", operator);
        condition.put("value", threshold);
        condition.put("windowSeconds", windowSeconds);

        RiskRule rule = new RiskRule(
                version,
                code,
                "Velocity test rule",
                "Synthetic test rule.",
                condition,
                score,
                true);
        version.publish();
        return rule;
    }

    private Transaction transaction() {
        return new Transaction(
                "VELOCITY-TEST-IDEMP-" + UUID.randomUUID(),
                "VELOCITY-TEST-EXT-" + UUID.randomUUID(),
                new Customer("VELOCITY-TEST-CUSTOMER-" + UUID.randomUUID()),
                "SYNTHETIC-INSTRUMENT-TOKEN",
                "SYNTHETIC-DEVICE-FINGERPRINT",
                "TEST-MERCHANT",
                new BigDecimal("900.00"),
                "ZAR",
                "ZA",
                TransactionChannel.CARD,
                Instant.parse("2026-11-30T10:15:30.123456Z"));
    }
}
