package za.co.fraudrisk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.risk.domain.RuleSetVersion;
import za.co.fraudrisk.risk.infrastructure.RiskRuleRepository;
import za.co.fraudrisk.risk.infrastructure.RuleSetVersionRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RiskRuleAdminControllerTest {

    private static final String ENDPOINT =
            "/api/v1/admin/risk-rule-sets";

    private static final String CREATE_RULE_REQUEST = """
            {
                "ruleCode": "HIGH_AMOUNT",
                "name": "High Amount",
                "description": "Flags high-value transactions",
                "conditionConfig": {
                    "field": "amount",
                    "operator": "GT",
                    "value": 1000
                },
                "score": 40
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RuleSetVersionRepository ruleSetVersionRepository;

    @Autowired
    private RiskRuleRepository riskRuleRepository;

    @Test
    void createsRuleAndReturnsLocationHeader() throws Exception {

        RuleSetVersion version = createDraft();

        MvcResult result = mockMvc.perform(
                        post(ENDPOINT + "/{versionId}/rules",
                                version.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(CREATE_RULE_REQUEST)
                )
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_JSON
                ))
                .andReturn();

        JsonNode response = readResponse(result);

        UUID riskRuleId = UUID.fromString(
                response.get("riskRuleId").stringValue()
        );

        assertEquals("HIGH_AMOUNT", response.get("ruleCode").stringValue());
        assertEquals("High Amount", response.get("name").stringValue());
        assertEquals(40, response.get("score").intValue());
        assertTrue(response.get("enabled").booleanValue());

        assertEquals(
                version.getRuleSetVersionId().toString(),
                response.get("ruleSetVersionId").stringValue()
        );

        assertNotNull(response.get("createdAt"));

        RiskRule savedRule = riskRuleRepository.findById(riskRuleId)
                .orElseThrow();

        assertEquals("HIGH_AMOUNT", savedRule.getRuleCode());
        assertEquals("High Amount", savedRule.getName());
        assertEquals(40, savedRule.getScore());
        assertTrue(savedRule.isEnabled());
    }

    @Test
    void createsRuleWithDisabledStatus() throws Exception {

        RuleSetVersion version = createDraft();

        String requestBody = """
                {
                    "ruleCode": "DISABLED_RULE",
                    "name": "Disabled Rule",
                    "conditionConfig": {
                        "field": "amount",
                        "operator": "GT",
                        "value": 5000
                    },
                    "score": 20,
                    "enabled": false
                }
                """;

        mockMvc.perform(
                        post(ENDPOINT + "/{versionId}/rules",
                                version.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody)
                )
                .andExpect(status().isCreated())
                .andExpect(result -> {

                    JsonNode response = readResponse(result);

                    assertFalse(response.get("enabled").booleanValue());
                });
    }

    @Test
    void listsRulesForRuleSetVersion() throws Exception {

        RuleSetVersion version = createDraft();

        createRule(version, "LOW_AMOUNT");
        createRule(version, "HIGH_AMOUNT");

        MvcResult result = mockMvc.perform(
                        get(ENDPOINT + "/{versionId}/rules",
                                version.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                )
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_JSON
                ))
                .andReturn();

        JsonNode response = readResponse(result);

        assertTrue(response.isArray());
        assertTrue(response.size() >= 2);

        int highAmountIndex = -1;
        int lowAmountIndex = -1;

        for (int i = 0; i < response.size(); i++) {

            String ruleCode = response.get(i)
                    .get("ruleCode")
                    .stringValue();

            if ("HIGH_AMOUNT".equals(ruleCode)) {
                highAmountIndex = i;
            }

            if ("LOW_AMOUNT".equals(ruleCode)) {
                lowAmountIndex = i;
            }
        }

        assertTrue(highAmountIndex >= 0);
        assertTrue(lowAmountIndex >= 0);
        assertTrue(highAmountIndex < lowAmountIndex);
    }

    @Test
    void retrievesExistingRule() throws Exception {

        RuleSetVersion version = createDraft();
        RiskRule rule = createRule(version, "HIGH_AMOUNT");

        mockMvc.perform(
                        get(
                                ENDPOINT + "/{versionId}/rules/{ruleId}",
                                version.getRuleSetVersionId(),
                                rule.getRiskRuleId()
                        )
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                )
                .andExpect(status().isOk())
                .andExpect(result -> {

                    JsonNode response = readResponse(result);

                    assertEquals(
                            rule.getRiskRuleId().toString(),
                            response.get("riskRuleId").stringValue()
                    );

                    assertEquals(
                            "HIGH_AMOUNT",
                            response.get("ruleCode").stringValue()
                    );

                    assertEquals(
                            "High Amount",
                            response.get("name").stringValue()
                    );
                });
    }

    @Test
    void updatesRuleConfigurationWithoutChangingRuleCode()
            throws Exception {

        RuleSetVersion version = createDraft();
        RiskRule rule = createRule(version, "HIGH_AMOUNT");

        String requestBody = """
                {
                    "name": "Updated High Amount Rule",
                    "description": "Updated transaction threshold",
                    "conditionConfig": {
                        "field": "amount",
                        "operator": "GTE",
                        "value": 5000
                    },
                    "score": 75
                }
                """;

        mockMvc.perform(
                        put(
                                ENDPOINT + "/{versionId}/rules/{ruleId}",
                                version.getRuleSetVersionId(),
                                rule.getRiskRuleId()
                        )
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody)
                )
                .andExpect(status().isOk())
                .andExpect(result -> {

                    JsonNode response = readResponse(result);

                    assertEquals(
                            "HIGH_AMOUNT",
                            response.get("ruleCode").stringValue()
                    );

                    assertEquals(
                            "Updated High Amount Rule",
                            response.get("name").stringValue()
                    );

                    assertEquals(
                            "Updated transaction threshold",
                            response.get("description").stringValue()
                    );

                    assertEquals(
                            5000,
                            response.get("conditionConfig")
                                    .get("value")
                                    .intValue()
                    );

                    assertEquals(75, response.get("score").intValue());
                });

        RiskRule updatedRule = riskRuleRepository
                .findById(rule.getRiskRuleId())
                .orElseThrow();

        assertEquals("HIGH_AMOUNT", updatedRule.getRuleCode());
        assertEquals("Updated High Amount Rule", updatedRule.getName());
        assertEquals(75, updatedRule.getScore());
    }

    @Test
    void disablesAndEnablesRule() throws Exception {

        RuleSetVersion version = createDraft();
        RiskRule rule = createRule(version, "HIGH_AMOUNT");

        String disableRequest = """
                {
                    "enabled": false
                }
                """;

        mockMvc.perform(
                        patch(
                                ENDPOINT + "/{versionId}/rules/{ruleId}/enabled",
                                version.getRuleSetVersionId(),
                                rule.getRiskRuleId()
                        )
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(disableRequest)
                )
                .andExpect(status().isOk())
                .andExpect(result -> {

                    JsonNode response = readResponse(result);

                    assertFalse(response.get("enabled").booleanValue());
                });

        String enableRequest = """
                {
                    "enabled": true
                }
                """;

        mockMvc.perform(
                        patch(
                                ENDPOINT + "/{versionId}/rules/{ruleId}/enabled",
                                version.getRuleSetVersionId(),
                                rule.getRiskRuleId()
                        )
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(enableRequest)
                )
                .andExpect(status().isOk())
                .andExpect(result -> {

                    JsonNode response = readResponse(result);

                    assertTrue(response.get("enabled").booleanValue());
                });
    }

    @Test
    void rejectsDuplicateRuleCodeWithinSameVersion() throws Exception {

        RuleSetVersion version = createDraft();

        createRule(version, "HIGH_AMOUNT");

        mockMvc.perform(
                        post(ENDPOINT + "/{versionId}/rules",
                                version.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(CREATE_RULE_REQUEST)
                )
                .andExpect(status().isConflict())
                .andExpect(result -> {

                    JsonNode response = readResponse(result);

                    assertEquals(
                            "Duplicate risk rule code",
                            response.get("title").stringValue()
                    );
                });
    }

    @Test
    void rejectsInvalidConditionConfiguration() throws Exception {

        RuleSetVersion version = createDraft();

        String requestBody = """
                {
                    "ruleCode": "INVALID_FIELD",
                    "name": "Invalid Field Rule",
                    "conditionConfig": {
                        "field": "accountNumber",
                        "operator": "EQ",
                        "value": "12345"
                    },
                    "score": 40
                }
                """;

        mockMvc.perform(
                        post(ENDPOINT + "/{versionId}/rules",
                                version.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody)
                )
                .andExpect(status().isBadRequest())
                .andExpect(result -> {

                    JsonNode response = readResponse(result);

                    assertEquals(
                            "Invalid request",
                            response.get("title").stringValue()
                    );
                });
    }

    @Test
    void rejectsRuleScoreAboveOneHundred() throws Exception {

        RuleSetVersion version = createDraft();

        String requestBody = """
                {
                    "ruleCode": "INVALID_SCORE",
                    "name": "Invalid Score Rule",
                    "conditionConfig": {
                        "field": "amount",
                        "operator": "GT",
                        "value": 1000
                    },
                    "score": 101
                }
                """;

        mockMvc.perform(
                        post(ENDPOINT + "/{versionId}/rules",
                                version.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody)
                )
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsRuleNameLongerThan120Characters() throws Exception {

        RuleSetVersion version = createDraft();

        String longName = "A".repeat(121);

        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of(
                        "ruleCode", "LONG_NAME",
                        "name", longName,
                        "conditionConfig", amountCondition(),
                        "score", 40
                )
        );

        mockMvc.perform(
                        post(ENDPOINT + "/{versionId}/rules",
                                version.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody)
                )
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsModificationOfPublishedRuleSet() throws Exception {

        RuleSetVersion version = createDraft();
        RiskRule rule = createRule(version, "HIGH_AMOUNT");

        version.publish();
        ruleSetVersionRepository.saveAndFlush(version);

        String requestBody = """
                {
                    "name": "Updated Rule",
                    "description": "Should not be updated",
                    "conditionConfig": {
                        "field": "amount",
                        "operator": "GT",
                        "value": 5000
                    },
                    "score": 60
                }
                """;

        mockMvc.perform(
                        put(
                                ENDPOINT + "/{versionId}/rules/{ruleId}",
                                version.getRuleSetVersionId(),
                                rule.getRiskRuleId()
                        )
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody)
                )
                .andExpect(status().isConflict());

        RiskRule unchangedRule = riskRuleRepository
                .findById(rule.getRiskRuleId())
                .orElseThrow();

        assertEquals("High Amount", unchangedRule.getName());
        assertEquals(40, unchangedRule.getScore());
    }

    @Test
    void returnsNotFoundForUnknownRule() throws Exception {

        RuleSetVersion version = createDraft();

        mockMvc.perform(
                        get(
                                ENDPOINT + "/{versionId}/rules/{ruleId}",
                                version.getRuleSetVersionId(),
                                UUID.randomUUID()
                        )
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                )
                .andExpect(status().isNotFound())
                .andExpect(result -> {

                    JsonNode response = readResponse(result);

                    assertEquals(
                            "Risk rule not found",
                            response.get("title").stringValue()
                    );
                });
    }

    @Test
    void returnsNotFoundWhenRuleBelongsToAnotherVersion()
            throws Exception {

        RuleSetVersion firstVersion = createDraft();
        RuleSetVersion secondVersion = createDraft();

        RiskRule rule = createRule(firstVersion, "HIGH_AMOUNT");

        mockMvc.perform(
                        get(
                                ENDPOINT + "/{versionId}/rules/{ruleId}",
                                secondVersion.getRuleSetVersionId(),
                                rule.getRiskRuleId()
                        )
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                )
                .andExpect(status().isNotFound());
    }

    @Test
    void returnsNotFoundForUnknownRuleSetVersion() throws Exception {

        mockMvc.perform(
                        get(
                                ENDPOINT + "/{versionId}/rules",
                                UUID.randomUUID()
                        )
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                )
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsAccessForNonAdministrator() throws Exception {

        RuleSetVersion version = createDraft();

        mockMvc.perform(
                        get(
                                ENDPOINT + "/{versionId}/rules",
                                version.getRuleSetVersionId()
                        )
                                .with(user("ordinary-user").roles("USER"))
                )
                .andExpect(status().isForbidden());
    }

    @Test
    void requiresAuthenticationForAdministratorEndpoints()
            throws Exception {

        RuleSetVersion version = createDraft();

        mockMvc.perform(
                        get(
                                ENDPOINT + "/{versionId}/rules",
                                version.getRuleSetVersionId()
                        )
                )
                .andExpect(status().isUnauthorized());
    }

    @Test
    void requiresCsrfTokenForRuleCreation() throws Exception {

        RuleSetVersion version = createDraft();

        mockMvc.perform(
                        post(ENDPOINT + "/{versionId}/rules",
                                version.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(CREATE_RULE_REQUEST)
                )
                .andExpect(status().isForbidden());
    }

    private RuleSetVersion createDraft() {

        int versionNumber = Math.toIntExact(
                ruleSetVersionRepository.nextVersionNumber()
        );

        return ruleSetVersionRepository.saveAndFlush(
                new RuleSetVersion(
                        versionNumber,
                        "Risk rule administration integration test",
                        "TEST"
                )
        );
    }

    private RiskRule createRule(
            RuleSetVersion version,
            String ruleCode) {

        RiskRule rule = new RiskRule(
                version,
                ruleCode,
                "High Amount",
                "Flags high-value transactions",
                amountCondition(),
                40,
                true
        );

        return riskRuleRepository.saveAndFlush(rule);
    }

    private ObjectNode amountCondition() {

        ObjectNode condition = JsonNodeFactory.instance.objectNode();

        condition.put("field", "amount");
        condition.put("operator", "GT");
        condition.put("value", 1000);

        return condition;
    }

    private JsonNode readResponse(MvcResult result) throws Exception {

        return objectMapper.readTree(
                result.getResponse().getContentAsString()
        );
    }
}