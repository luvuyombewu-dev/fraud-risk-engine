
package za.co.fraudrisk.risk.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import za.co.fraudrisk.customer.domain.Customer;
import za.co.fraudrisk.risk.domain.RiskOutcome;
import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.risk.domain.RuleSetVersion;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionChannel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RiskRuleEvaluatorTest {

    private final RiskScoringPolicy scoringPolicy =
            new RiskScoringPolicy(30, 70);

    private final RiskRuleEvaluator evaluator =
            new RiskRuleEvaluator(scoringPolicy);

    @Test
    void matchesHighAmountRuleAndReturnsExplanation() {

        RuleSetVersion version = draftVersion();

        RiskRule rule = createRule(
                version,
                "HIGH_AMOUNT",
                amountCondition("GT", "1000"),
                35,
                true
        );

        version.publish();

        RiskEvaluationResult result = evaluator.evaluate(
                createTransaction(new BigDecimal("1500.0000")),
                List.of(rule)
        );

        assertEquals(35, result.riskScore());
        assertEquals(RiskOutcome.REVIEW, result.outcome());
        assertEquals(1, result.matchedRules().size());
        assertEquals(
                "HIGH_AMOUNT",
                result.matchedRules().get(0).rule().getRuleCode()
        );
        assertTrue(
                result.matchedRules().get(0).explanation().contains("amount GT 1000")
        );
    }

    @Test
    void returnsPassWhenNoRulesMatch() {

        RuleSetVersion version = draftVersion();

        RiskRule rule = createRule(
                version,
                "VERY_HIGH_AMOUNT",
                amountCondition("GT", "5000"),
                50,
                true
        );

        version.publish();

        RiskEvaluationResult result = evaluator.evaluate(
                createTransaction(new BigDecimal("1000.00")),
                List.of(rule)
        );

        assertEquals(0, result.riskScore());
        assertEquals(RiskOutcome.PASS, result.outcome());
        assertTrue(result.matchedRules().isEmpty());
    }

    @Test
    void capsAggregatedRiskScoreAtOneHundred() {

        RuleSetVersion version = draftVersion();

        RiskRule first = createRule(
                version,
                "AMOUNT_RULE_A",
                amountCondition("GT", "100"),
                60,
                true
        );

        RiskRule second = createRule(
                version,
                "AMOUNT_RULE_B",
                amountCondition("GTE", "100"),
                50,
                true
        );

        version.publish();

        RiskEvaluationResult result = evaluator.evaluate(
                createTransaction(new BigDecimal("500.00")),
                List.of(second, first)
        );

        assertEquals(100, result.riskScore());
        assertEquals(RiskOutcome.BLOCK, result.outcome());
        assertEquals(2, result.matchedRules().size());

        assertEquals(
                "AMOUNT_RULE_A",
                result.matchedRules().get(0).rule().getRuleCode()
        );

        assertEquals(
                "AMOUNT_RULE_B",
                result.matchedRules().get(1).rule().getRuleCode()
        );
    }

    @Test
    void supportsAllNumericComparisonOperators() {

        RuleSetVersion version = draftVersion();

        List<RiskRule> rules = List.of(
                createRule(version, "RULE_GT",
                        amountCondition("GT", "1000"), 10, true),
                createRule(version, "RULE_GTE",
                        amountCondition("GTE", "1500"), 10, true),
                createRule(version, "RULE_LT",
                        amountCondition("LT", "2000"), 10, true),
                createRule(version, "RULE_LTE",
                        amountCondition("LTE", "1500"), 10, true),
                createRule(version, "RULE_EQ",
                        amountCondition("EQ", "1500.0"), 10, true),
                createRule(version, "RULE_NE",
                        amountCondition("NE", "1499"), 10, true)
        );

        version.publish();

        RiskEvaluationResult result = evaluator.evaluate(
                createTransaction(new BigDecimal("1500.0000")),
                rules
        );

        assertEquals(60, result.riskScore());
        assertEquals(RiskOutcome.REVIEW, result.outcome());
        assertEquals(6, result.matchedRules().size());
    }

    @Test
    void supportsInAndNotInOperators() {

        RuleSetVersion version = draftVersion();

        RiskRule channelRule = createRule(
                version,
                "CHANNEL_ALLOWLIST",
                arrayCondition("channel", "IN", "CARD", "ATM"),
                15,
                true
        );

        RiskRule currencyRule = createRule(
                version,
                "CURRENCY_EXCLUSION",
                arrayCondition("currency", "NOT_IN", "USD", "EUR"),
                15,
                true
        );

        version.publish();

        RiskEvaluationResult result = evaluator.evaluate(
                createTransaction(new BigDecimal("250.00")),
                List.of(channelRule, currencyRule)
        );

        assertEquals(30, result.riskScore());
        assertEquals(RiskOutcome.REVIEW, result.outcome());
        assertEquals(2, result.matchedRules().size());
    }

    @Test
    void evaluatesCountryAndMerchantReferenceFields() {

        RuleSetVersion version = draftVersion();

        RiskRule countryRule = createRule(
                version,
                "COUNTRY_MATCH",
                stringCondition("countryCode", "EQ", "ZA"),
                20,
                true
        );

        RiskRule merchantRule = createRule(
                version,
                "MERCHANT_MATCH",
                stringCondition("merchantReference", "EQ", "MERCHANT-TEST-001"),
                20,
                true
        );

        version.publish();

        RiskEvaluationResult result = evaluator.evaluate(
                createTransaction(new BigDecimal("400.00")),
                List.of(countryRule, merchantRule)
        );

        assertEquals(40, result.riskScore());
        assertEquals(RiskOutcome.REVIEW, result.outcome());
        assertEquals(2, result.matchedRules().size());
    }

    @Test
    void supportsNullEqualityForOptionalTransactionAttributes() {

        RuleSetVersion version = draftVersion();

        RiskRule rule = createRule(
                version,
                "MISSING_COUNTRY",
                stringCondition("countryCode", "EQ", null),
                30,
                true
        );

        Transaction transaction = createTransaction(
                new BigDecimal("200.00"),
                "ZAR",
                null,
                TransactionChannel.CARD,
                "MERCHANT-TEST-001"
        );

        version.publish();

        RiskEvaluationResult result = evaluator.evaluate(
                transaction,
                List.of(rule)
        );

        assertEquals(30, result.riskScore());
        assertEquals(RiskOutcome.REVIEW, result.outcome());
        assertEquals(1, result.matchedRules().size());
    }

    @Test
    void ignoresDisabledRules() {

        RuleSetVersion version = draftVersion();

        RiskRule disabledRule = createRule(
                version,
                "DISABLED_RULE",
                stringCondition("unsupportedField", "EQ", "VALUE"),
                90,
                false
        );

        version.publish();

        RiskEvaluationResult result = evaluator.evaluate(
                createTransaction(new BigDecimal("1000.00")),
                List.of(disabledRule)
        );

        assertEquals(0, result.riskScore());
        assertEquals(RiskOutcome.PASS, result.outcome());
        assertTrue(result.matchedRules().isEmpty());
    }

    @Test
    void rejectsUnsupportedTransactionFields() {

        RuleSetVersion version = draftVersion();

        RiskRule rule = createRule(
                version,
                "INVALID_FIELD",
                stringCondition("accountNumber", "EQ", "12345"),
                20,
                true
        );

        version.publish();

        assertThrows(
                InvalidRiskRuleException.class,
                () -> evaluator.evaluate(
                        createTransaction(new BigDecimal("100.00")),
                        List.of(rule)
                )
        );
    }

    @Test
    void rejectsUnsupportedOperators() {

        RuleSetVersion version = draftVersion();

        RiskRule rule = createRule(
                version,
                "INVALID_OPERATOR",
                amountCondition("BETWEEN", "100"),
                20,
                true
        );

        version.publish();

        assertThrows(
                InvalidRiskRuleException.class,
                () -> evaluator.evaluate(
                        createTransaction(new BigDecimal("100.00")),
                        List.of(rule)
                )
        );
    }

    @Test
    void rejectsNonNumericAmountConditions() {

        RuleSetVersion version = draftVersion();

        RiskRule rule = createRule(
                version,
                "INVALID_AMOUNT",
                stringCondition("amount", "GT", "1000"),
                20,
                true
        );

        version.publish();

        assertThrows(
                InvalidRiskRuleException.class,
                () -> evaluator.evaluate(
                        createTransaction(new BigDecimal("1500.00")),
                        List.of(rule)
                )
        );
    }

    @Test
    void rejectsRulesFromDraftRuleSets() {

        RuleSetVersion draftVersion = new RuleSetVersion(
                nextVersionNumber(),
                "Draft evaluation test",
                "TEST"
        );

        RiskRule rule = createRule(
                draftVersion,
                "DRAFT_RULE",
                amountCondition("GT", "100"),
                20,
                true
        );

        assertThrows(
                InvalidRiskRuleException.class,
                () -> evaluator.evaluate(
                        createTransaction(new BigDecimal("500.00")),
                        List.of(rule)
                )
        );
    }

    @Test
    void usesConfiguredOutcomeThresholds() {

        RiskRuleEvaluator customEvaluator = new RiskRuleEvaluator(
                new RiskScoringPolicy(20, 80)
        );

        RuleSetVersion version = draftVersion();

        RiskRule reviewRule = createRule(
                version,
                "CUSTOM_REVIEW",
                amountCondition("GT", "100"),
                20,
                true
        );

        RiskRule blockRule = createRule(
                version,
                "CUSTOM_BLOCK",
                amountCondition("GT", "100"),
                60,
                true
        );

        Transaction transaction = createTransaction(
                new BigDecimal("500.00")
        );

        version.publish();

        RiskEvaluationResult reviewResult = customEvaluator.evaluate(
                transaction,
                List.of(reviewRule)
        );

        RiskEvaluationResult blockResult = customEvaluator.evaluate(
                transaction,
                List.of(reviewRule, blockRule)
        );

        assertEquals(20, reviewResult.riskScore());
        assertEquals(RiskOutcome.REVIEW, reviewResult.outcome());

        assertEquals(80, blockResult.riskScore());
        assertEquals(RiskOutcome.BLOCK, blockResult.outcome());
    }

    // Condition configuration validation tests

    @Test
    void validatesSupportedConditionConfiguration() {

        evaluator.validateCondition(
                amountCondition("GT", "1000"),
                "HIGH_AMOUNT"
        );
    }

    @Test
    void rejectsUnsupportedConditionDuringConfigurationValidation() {

        assertThrows(
                InvalidRiskRuleException.class,
                () -> evaluator.validateCondition(
                        stringCondition("accountNumber", "EQ", "12345"),
                        "INVALID_FIELD"
                )
        );
    }

    @Test
    void rejectsUnsupportedOperatorDuringConfigurationValidation() {

        assertThrows(
                InvalidRiskRuleException.class,
                () -> evaluator.validateCondition(
                        amountCondition("BETWEEN", "1000"),
                        "INVALID_OPERATOR"
                )
        );
    }

    private RuleSetVersion draftVersion() {

        return new RuleSetVersion(
                nextVersionNumber(),
                "Risk evaluator unit test",
                "TEST"
        );
    }

    private int nextVersionNumber() {

        int number = UUID.randomUUID().hashCode() & Integer.MAX_VALUE;

        return number == 0 ? 1 : number;
    }

    private RiskRule createRule(
            RuleSetVersion version,
            String ruleCode,
            ObjectNode condition,
            int score,
            boolean enabled) {

        return new RiskRule(
                version,
                ruleCode,
                "Test rule " + ruleCode,
                "Deterministic evaluator unit test rule.",
                condition,
                score,
                enabled
        );
    }

    private ObjectNode amountCondition(
            String operator,
            String expectedAmount) {

        ObjectNode condition = JsonNodeFactory.instance.objectNode();

        condition.put("field", "amount");
        condition.put("operator", operator);
        condition.put("value", new BigDecimal(expectedAmount));

        return condition;
    }

    private ObjectNode stringCondition(
            String field,
            String operator,
            String expectedValue) {

        ObjectNode condition = JsonNodeFactory.instance.objectNode();

        condition.put("field", field);
        condition.put("operator", operator);

        if (expectedValue == null) {
            condition.putNull("value");
        } else {
            condition.put("value", expectedValue);
        }

        return condition;
    }

    private ObjectNode arrayCondition(
            String field,
            String operator,
            String... values) {

        ObjectNode condition = JsonNodeFactory.instance.objectNode();

        condition.put("field", field);
        condition.put("operator", operator);

        var array = condition.putArray("value");

        for (String value : values) {
            array.add(value);
        }

        return condition;
    }

    private Transaction createTransaction(BigDecimal amount) {

        return createTransaction(
                amount,
                "ZAR",
                "ZA",
                TransactionChannel.CARD,
                "MERCHANT-TEST-001"
        );
    }

    private Transaction createTransaction(
            BigDecimal amount,
            String currency,
            String countryCode,
            TransactionChannel channel,
            String merchantReference) {

        Customer customer = new Customer(
                "RISK-UNIT-" + UUID.randomUUID()
        );

        return new Transaction(
                "RISK-IDEMP-" + UUID.randomUUID(),
                null,
                customer,
                "SYNTHETIC-TOKEN-" + UUID.randomUUID(),
                null,
                merchantReference,
                amount,
                currency,
                countryCode,
                channel,
                Instant.parse("2026-11-12T10:15:30.123456Z")
        );
    }
}
