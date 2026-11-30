package za.co.fraudrisk.risk.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

class RiskRuleTest {

    @Test
    void createsRuleWithNormalizedValues() {

        RiskRule rule = new RiskRule(
                draftVersion(),
                "HIGH_AMOUNT",
                " High Amount ",
                " Flags high-value transactions ",
                amountCondition(),
                40,
                true
        );

        assertEquals("HIGH_AMOUNT", rule.getRuleCode());
        assertEquals("High Amount", rule.getName());
        assertEquals("Flags high-value transactions", rule.getDescription());
        assertEquals(40, rule.getScore());
        assertTrue(rule.isEnabled());
        assertNotNull(rule.getCreatedAt());
        assertEquals(RuleSetStatus.DRAFT, rule.getRuleSetVersion().getStatus());
    }

    @Test
    void createsRuleWithNullDescription() {

        RiskRule rule = new RiskRule(
                draftVersion(),
                "HIGH_AMOUNT",
                "High Amount",
                null,
                amountCondition(),
                40,
                true
        );

        assertNull(rule.getDescription());
    }

    @Test
    void normalizesBlankDescriptionToNull() {

        RiskRule rule = new RiskRule(
                draftVersion(),
                "HIGH_AMOUNT",
                "High Amount",
                "   ",
                amountCondition(),
                40,
                true
        );

        assertNull(rule.getDescription());
    }

    @Test
    void defensivelyCopiesConditionConfiguration() {

        ObjectNode originalConfig = amountCondition();

        RiskRule rule = new RiskRule(
                draftVersion(),
                "HIGH_AMOUNT",
                "High Amount",
                null,
                originalConfig,
                40,
                true
        );

        originalConfig.put("value", 5000);

        assertEquals(
                1000,
                rule.getConditionConfig().get("value").asInt()
        );

        ObjectNode exposedConfig = (ObjectNode) rule.getConditionConfig();
        exposedConfig.put("value", 9000);

        assertEquals(
                1000,
                rule.getConditionConfig().get("value").asInt()
        );
    }

    @Test
    void updatesConfigurationOnDraftRuleSet() {

        RiskRule rule = createRule();

        rule.updateConfiguration(
                " Updated Country Rule ",
                " Updated description ",
                countryCondition(),
                75
        );

        assertEquals("HIGH_AMOUNT", rule.getRuleCode());
        assertEquals("Updated Country Rule", rule.getName());
        assertEquals("Updated description", rule.getDescription());
        assertEquals("countryCode", rule.getConditionConfig().get("field").asText());
        assertEquals("ZA", rule.getConditionConfig().get("value").asText());
        assertEquals(75, rule.getScore());
    }

    @Test
    void updateConfigurationDefensivelyCopiesCondition() {

        RiskRule rule = createRule();
        ObjectNode updatedConfig = countryCondition();

        rule.updateConfiguration(
                "Country Rule",
                "Checks transaction country",
                updatedConfig,
                50
        );

        updatedConfig.put("value", "US");

        assertEquals(
                "ZA",
                rule.getConditionConfig().get("value").asText()
        );
    }

    @Test
    void updateConfigurationCanClearDescription() {

        RiskRule rule = createRule();

        rule.updateConfiguration(
                "Updated Rule",
                "   ",
                amountCondition(),
                50
        );

        assertNull(rule.getDescription());
    }

    @Test
    void rejectsInvalidUpdateWithoutPartiallyModifyingRule() {

        RiskRule rule = createRule();

        assertThrows(
                IllegalArgumentException.class,
                () -> rule.updateConfiguration(
                        "Changed Name",
                        "Changed Description",
                        countryCondition(),
                        101
                )
        );

        assertEquals("High Amount", rule.getName());
        assertEquals(
                "Flags high-value transactions",
                rule.getDescription()
        );
        assertEquals(
                "amount",
                rule.getConditionConfig().get("field").asText()
        );
        assertEquals(
                1000,
                rule.getConditionConfig().get("value").asInt()
        );
        assertEquals(40, rule.getScore());
    }

    @Test
    void enablesAndDisablesRuleOnDraftRuleSet() {

        RiskRule rule = createRule();

        rule.disable();

        assertFalse(rule.isEnabled());

        rule.enable();

        assertTrue(rule.isEnabled());
    }

    @Test
    void rejectsRuleCreationForPublishedRuleSet() {

        RuleSetVersion version = publishedVersion();

        assertThrows(
                IllegalStateException.class,
                () -> new RiskRule(
                        version,
                        "HIGH_AMOUNT",
                        "High Amount",
                        null,
                        amountCondition(),
                        40,
                        true
                )
        );
    }

    @Test
    void rejectsConfigurationUpdateForPublishedRuleSet() {

        RuleSetVersion version = draftVersion();
        RiskRule rule = createRule(version);

        version.publish();

        assertThrows(
                IllegalStateException.class,
                () -> rule.updateConfiguration(
                        "Updated Rule",
                        "Updated description",
                        countryCondition(),
                        50
                )
        );
    }

    @Test
    void rejectsEnableAndDisableForPublishedRuleSet() {

        RuleSetVersion version = draftVersion();
        RiskRule rule = createRule(version);

        version.publish();

        assertThrows(
                IllegalStateException.class,
                rule::enable
        );

        assertThrows(
                IllegalStateException.class,
                rule::disable
        );
    }

    @Test
    void rejectsInvalidRuleCode() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RiskRule(
                        draftVersion(),
                        "high_amount",
                        "High Amount",
                        null,
                        amountCondition(),
                        40,
                        true
                )
        );
    }

    @Test
    void rejectsBlankRuleName() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RiskRule(
                        draftVersion(),
                        "HIGH_AMOUNT",
                        "   ",
                        null,
                        amountCondition(),
                        40,
                        true
                )
        );
    }

    @Test
    void rejectsRuleNameLongerThan120Characters() {

        String longName = "A".repeat(121);

        assertThrows(
                IllegalArgumentException.class,
                () -> new RiskRule(
                        draftVersion(),
                        "HIGH_AMOUNT",
                        longName,
                        null,
                        amountCondition(),
                        40,
                        true
                )
        );
    }

    @Test
    void rejectsNullConditionConfiguration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RiskRule(
                        draftVersion(),
                        "HIGH_AMOUNT",
                        "High Amount",
                        null,
                        null,
                        40,
                        true
                )
        );
    }

    @Test
    void rejectsArrayConditionConfiguration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RiskRule(
                        draftVersion(),
                        "HIGH_AMOUNT",
                        "High Amount",
                        null,
                        JsonNodeFactory.instance.arrayNode(),
                        40,
                        true
                )
        );
    }

    @Test
    void rejectsScoreBelowZero() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RiskRule(
                        draftVersion(),
                        "HIGH_AMOUNT",
                        "High Amount",
                        null,
                        amountCondition(),
                        -1,
                        true
                )
        );
    }

    @Test
    void rejectsScoreAboveOneHundred() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RiskRule(
                        draftVersion(),
                        "HIGH_AMOUNT",
                        "High Amount",
                        null,
                        amountCondition(),
                        101,
                        true
                )
        );
    }

    @Test
    void acceptsBoundaryScores() {

        RiskRule zeroScoreRule = new RiskRule(
                draftVersion(),
                "ZERO_SCORE",
                "Zero Score",
                null,
                amountCondition(),
                0,
                true
        );

        RiskRule maximumScoreRule = new RiskRule(
                draftVersion(),
                "MAX_SCORE",
                "Maximum Score",
                null,
                amountCondition(),
                100,
                true
        );

        assertEquals(0, zeroScoreRule.getScore());
        assertEquals(100, maximumScoreRule.getScore());
    }

    private RiskRule createRule() {
        return createRule(draftVersion());
    }

    private RiskRule createRule(RuleSetVersion version) {

        return new RiskRule(
                version,
                "HIGH_AMOUNT",
                "High Amount",
                "Flags high-value transactions",
                amountCondition(),
                40,
                true
        );
    }

    private RuleSetVersion draftVersion() {

        return new RuleSetVersion(
                1,
                "Test rule set",
                "test-admin"
        );
    }

    private RuleSetVersion publishedVersion() {

        RuleSetVersion version = draftVersion();
        version.publish();

        return version;
    }

    private ObjectNode amountCondition() {

        ObjectNode condition = JsonNodeFactory.instance.objectNode();

        condition.put("field", "amount");
        condition.put("operator", "GT");
        condition.put("value", 1000);

        return condition;
    }

    private ObjectNode countryCondition() {

        ObjectNode condition = JsonNodeFactory.instance.objectNode();

        condition.put("field", "countryCode");
        condition.put("operator", "EQ");
        condition.put("value", "ZA");

        return condition;
    }
}