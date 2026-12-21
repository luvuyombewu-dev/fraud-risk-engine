package za.co.fraudrisk;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import za.co.fraudrisk.risk.application.RuleSetLifecycleService;
import za.co.fraudrisk.risk.application.RuleSetValidationFailedException;
import za.co.fraudrisk.risk.domain.RiskEngineConfiguration;
import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.risk.domain.RuleSetStatus;
import za.co.fraudrisk.risk.domain.RuleSetVersion;
import za.co.fraudrisk.risk.infrastructure.RiskEngineConfigurationRepository;
import za.co.fraudrisk.risk.infrastructure.RiskRuleRepository;
import za.co.fraudrisk.risk.infrastructure.RuleSetVersionRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RuleSetLifecycleControllerTest {

    private static final String ENDPOINT = "/api/v1/admin/risk-rule-sets";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RuleSetLifecycleService lifecycleService;

    @Autowired
    private RuleSetVersionRepository ruleSetVersionRepository;

    @Autowired
    private RiskRuleRepository riskRuleRepository;

    @Autowired
    private RiskEngineConfigurationRepository configurationRepository;

    @Test
    void validatesAndPublishesValidDraftWithoutActivatingIt() throws Exception {

        RiskEngineConfiguration initialConfiguration = configurationRepository
                .findById(RiskEngineConfiguration.CONFIGURATION_ID)
                .orElseThrow();

        UUID previousActiveVersionId =
                initialConfiguration.getActiveRuleSetVersion() == null
                        ? null
                        : initialConfiguration.getActiveRuleSetVersion()
                                .getRuleSetVersionId();

        RuleSetVersion draft = createDraft(true);

        MvcResult validationResult = mockMvc.perform(
                        get(ENDPOINT + "/{id}/validate", draft.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                )
                .andExpect(status().isOk())
                .andReturn();

        JsonNode validation = readResponse(validationResult);
        assertTrue(validation.get("valid").booleanValue());
        assertEquals(1, validation.get("totalRules").intValue());
        assertEquals(1, validation.get("enabledRules").intValue());

        mockMvc.perform(
                        post(ENDPOINT + "/{id}/publish", draft.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                )
                .andExpect(status().isOk());

        assertEquals(
                RuleSetStatus.PUBLISHED,
                ruleSetVersionRepository.findById(draft.getRuleSetVersionId())
                        .orElseThrow().getStatus()
        );

        RiskEngineConfiguration configuration = configurationRepository
                .findById(RiskEngineConfiguration.CONFIGURATION_ID)
                .orElseThrow();

        UUID activeVersionId = configuration.getActiveRuleSetVersion() == null
                ? null
                : configuration.getActiveRuleSetVersion().getRuleSetVersionId();

        assertEquals(previousActiveVersionId, activeVersionId);
    }

    @Test
    void rejectsPublishingASetWithNoRulesAndReturnsValidationIssues()
            throws Exception {

        RuleSetVersion draft = createDraft(false);

        MvcResult result = mockMvc.perform(
                        post(ENDPOINT + "/{id}/publish", draft.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                )
                .andExpect(status().isUnprocessableEntity())
                .andReturn();

        JsonNode response = readResponse(result);
        assertEquals(
                "Risk rule-set validation failed",
                response.get("title").stringValue()
        );
        assertFalse(response.get("validation").get("valid").booleanValue());
        assertEquals(
                "NO_RULES",
                response.get("validation").get("issues").get(0).get("code").stringValue()
        );
        assertEquals(
                RuleSetStatus.DRAFT,
                ruleSetVersionRepository.findById(draft.getRuleSetVersionId())
                        .orElseThrow().getStatus()
        );
    }

    @Test
    void rejectsPublishingASetWithNoEnabledRulesAndReturnsValidationIssues()
            throws Exception {

        RuleSetVersion draft = createDraft(false);

        ObjectNode condition = JsonNodeFactory.instance.objectNode();
        condition.put("field", "amount");
        condition.put("operator", "GT");
        condition.put("value", 1000);

        String ruleCode = "DISABLED_" + UUID.randomUUID()
                .toString().replace("-", "").substring(0, 12).toUpperCase();

        riskRuleRepository.saveAndFlush(
                new RiskRule(
                        draft,
                        ruleCode,
                        "Disabled lifecycle rule",
                        "A disabled rule used to verify publication validation.",
                        condition,
                        45,
                        false
                )
        );

        MvcResult result = mockMvc.perform(
                        post(ENDPOINT + "/{id}/publish", draft.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                )
                .andExpect(status().isUnprocessableEntity())
                .andReturn();

        JsonNode response = readResponse(result);
        JsonNode validation = response.get("validation");

        assertEquals("Risk rule-set validation failed", response.get("title").stringValue());
        assertFalse(validation.get("valid").booleanValue());
        assertEquals(1, validation.get("totalRules").intValue());
        assertEquals(0, validation.get("enabledRules").intValue());
        assertEquals(
                "NO_ENABLED_RULES",
                validation.get("issues").get(0).get("code").stringValue()
        );
        assertEquals(
                RuleSetStatus.DRAFT,
                ruleSetVersionRepository.findById(draft.getRuleSetVersionId())
                        .orElseThrow().getStatus()
        );
    }

    @Test
    void rejectsPublishingASetWithAnInvalidRuleConditionAndReturnsValidationIssues()
            throws Exception {

        RuleSetVersion draft = createDraft(false);

        ObjectNode invalidCondition = JsonNodeFactory.instance.objectNode();
        invalidCondition.put("field", "accountNumber");
        invalidCondition.put("operator", "EQ");
        invalidCondition.put("value", "12345");

        String ruleCode = "INVALID_CONDITION_" + UUID.randomUUID()
                .toString().replace("-", "").substring(0, 12).toUpperCase();

        riskRuleRepository.saveAndFlush(
                new RiskRule(
                        draft,
                        ruleCode,
                        "Invalid lifecycle rule",
                        "An invalid condition used to verify publication validation.",
                        invalidCondition,
                        45,
                        true
                )
        );

        MvcResult result = mockMvc.perform(
                        post(ENDPOINT + "/{id}/publish", draft.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                )
                .andExpect(status().isUnprocessableEntity())
                .andReturn();

        JsonNode response = readResponse(result);
        JsonNode validation = response.get("validation");
        JsonNode issue = validation.get("issues").get(0);

        assertEquals("Risk rule-set validation failed", response.get("title").stringValue());
        assertFalse(validation.get("valid").booleanValue());
        assertEquals(1, validation.get("totalRules").intValue());
        assertEquals(1, validation.get("enabledRules").intValue());
        assertEquals(ruleCode, issue.get("ruleCode").stringValue());
        assertEquals("INVALID_CONDITION", issue.get("code").stringValue());
        assertEquals(
                RuleSetStatus.DRAFT,
                ruleSetVersionRepository.findById(draft.getRuleSetVersionId())
                        .orElseThrow().getStatus()
        );
    }

    @Test
    void activatesPublishedVersionAndReturnsItAsActive() throws Exception {

        RuleSetVersion published = publishValidDraft();

        mockMvc.perform(
                        post(ENDPOINT + "/{id}/activate", published.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                )
                .andExpect(status().isOk());

        MvcResult result = mockMvc.perform(
                        get(ENDPOINT + "/active")
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                )
                .andExpect(status().isOk())
                .andReturn();

        assertEquals(
                published.getRuleSetVersionId().toString(),
                readResponse(result).get("ruleSetVersionId").stringValue()
        );
    }

    @Test
    void preventsRetiringTheActiveVersion() throws Exception {

        RuleSetVersion published = publishValidDraft();
        lifecycleService.activate(published.getRuleSetVersionId());

        mockMvc.perform(
                        post(ENDPOINT + "/{id}/retire", published.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                )
                .andExpect(status().isConflict());

        assertEquals(
                RuleSetStatus.PUBLISHED,
                ruleSetVersionRepository.findById(published.getRuleSetVersionId())
                        .orElseThrow().getStatus()
        );
    }

    @Test
    void rollsBackToAnOlderPublishedVersion() throws Exception {

        RuleSetVersion older = publishValidDraft();
        RuleSetVersion newer = publishValidDraft();
        lifecycleService.activate(newer.getRuleSetVersionId());

        mockMvc.perform(
                        post(ENDPOINT + "/{id}/rollback", older.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                )
                .andExpect(status().isOk());

        RiskEngineConfiguration configuration = configurationRepository
                .findById(RiskEngineConfiguration.CONFIGURATION_ID)
                .orElseThrow();

        assertEquals(
                older.getRuleSetVersionId(),
                configuration.getActiveRuleSetVersion().getRuleSetVersionId()
        );
    }

    @Test
    void rejectsActivatingPublishedVersionThatFailsValidation() {

        RuleSetVersion invalid = createDraft(false);
        invalid.publish();
        ruleSetVersionRepository.saveAndFlush(invalid);

        assertThrows(
                RuleSetValidationFailedException.class,
                () -> lifecycleService.activate(invalid.getRuleSetVersionId())
        );
    }

    @Test
    void retiresPublishedVersionWhenItIsNotActive() throws Exception {

        RuleSetVersion older = publishValidDraft();
        RuleSetVersion active = publishValidDraft();
        lifecycleService.activate(active.getRuleSetVersionId());

        mockMvc.perform(
                        post(ENDPOINT + "/{id}/retire", older.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                )
                .andExpect(status().isOk());

        assertEquals(
                RuleSetStatus.RETIRED,
                ruleSetVersionRepository.findById(older.getRuleSetVersionId())
                        .orElseThrow().getStatus()
        );
    }

    private RuleSetVersion publishValidDraft() {

        RuleSetVersion draft = createDraft(true);
        lifecycleService.publish(draft.getRuleSetVersionId());

        return ruleSetVersionRepository.findById(draft.getRuleSetVersionId())
                .orElseThrow();
    }

    private RuleSetVersion createDraft(boolean includeRule) {

        RuleSetVersion draft = ruleSetVersionRepository.saveAndFlush(
                new RuleSetVersion(
                        Math.toIntExact(ruleSetVersionRepository.nextVersionNumber()),
                        "Rule-set lifecycle integration test",
                        "TEST"
                )
        );

        if (includeRule) {
            ObjectNode condition = JsonNodeFactory.instance.objectNode();
            condition.put("field", "amount");
            condition.put("operator", "GT");
            condition.put("value", 1000);

            String ruleCode = "LIFECYCLE_" + UUID.randomUUID()
                    .toString().replace("-", "").substring(0, 12).toUpperCase();

            riskRuleRepository.saveAndFlush(
                    new RiskRule(
                            draft,
                            ruleCode,
                            "Lifecycle amount rule",
                            "A valid rule used by lifecycle integration tests.",
                            condition,
                            45,
                            true
                    )
            );
        }

        return draft;
    }

    private JsonNode readResponse(MvcResult result) throws Exception {

        return objectMapper.readTree(
                result.getResponse().getContentAsString()
        );
    }
}
