package za.co.fraudrisk;

import java.math.BigDecimal;
import java.time.Instant;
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

import za.co.fraudrisk.customer.domain.Customer;
import za.co.fraudrisk.customer.infrastructure.CustomerRepository;
import za.co.fraudrisk.investigation.domain.InvestigationCase;
import za.co.fraudrisk.investigation.domain.InvestigationCaseSource;
import za.co.fraudrisk.investigation.domain.InvestigationCaseStatus;
import za.co.fraudrisk.investigation.infrastructure.InvestigationCaseEventRepository;
import za.co.fraudrisk.investigation.infrastructure.InvestigationCaseRepository;
import za.co.fraudrisk.risk.application.RiskEvaluationReceipt;
import za.co.fraudrisk.risk.application.RiskEvaluationService;
import za.co.fraudrisk.risk.domain.RiskEngineConfiguration;
import za.co.fraudrisk.risk.domain.RiskOutcome;
import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.risk.domain.RuleSetVersion;
import za.co.fraudrisk.risk.infrastructure.RiskEngineConfigurationRepository;
import za.co.fraudrisk.risk.infrastructure.RiskRuleRepository;
import za.co.fraudrisk.risk.infrastructure.RuleSetVersionRepository;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionChannel;
import za.co.fraudrisk.transaction.infrastructure.TransactionRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class InvestigationCaseControllerTest {

    private static final String ENDPOINT = "/api/v1/admin/investigations";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private RuleSetVersionRepository ruleSetVersionRepository;

    @Autowired
    private RiskEngineConfigurationRepository configurationRepository;

    @Autowired
    private RiskRuleRepository riskRuleRepository;

    @Autowired
    private RiskEvaluationService riskEvaluationService;

    @Autowired
    private InvestigationCaseRepository investigationCaseRepository;

    @Autowired
    private InvestigationCaseEventRepository eventRepository;

    @Test
    void automaticallyOpensCaseForReviewDecision() {

        Transaction transaction = createTransaction(new BigDecimal("1500.00"));
        createAndActivateRuleSet();

        RiskEvaluationReceipt receipt = riskEvaluationService.evaluate(
                transaction.getTransactionId());

        assertEquals(RiskOutcome.REVIEW, receipt.outcome());

        InvestigationCase investigationCase = investigationCaseRepository
                .findByRiskDecision_RiskDecisionId(receipt.riskDecisionId())
                .orElseThrow();

        assertEquals(InvestigationCaseSource.AUTOMATIC, investigationCase.getSource());
        assertEquals(InvestigationCaseStatus.OPEN, investigationCase.getStatus());
        assertEquals(1, eventRepository
                .findByInvestigationCase_InvestigationCaseIdOrderByCreatedAtAsc(
                        investigationCase.getInvestigationCaseId())
                .size());
    }

    @Test
    void passDecisionCanBeManuallyOpenedAssignedNotedAndResolved() throws Exception {

        Transaction transaction = createTransaction(new BigDecimal("100.00"));
        createAndActivateRuleSet();
        RiskEvaluationReceipt receipt = riskEvaluationService.evaluate(
                transaction.getTransactionId());

        assertEquals(RiskOutcome.PASS, receipt.outcome());
        assertFalse(investigationCaseRepository
                .existsByRiskDecision_RiskDecisionId(receipt.riskDecisionId()));

        MvcResult createdResult = mockMvc.perform(
                        post(ENDPOINT + "/decisions/{decisionId}", receipt.riskDecisionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                )
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn();

        JsonNode created = readResponse(createdResult);
        UUID caseId = UUID.fromString(
                created.get("investigationCase").get("investigationCaseId").stringValue());

        String assignmentRequest = """
                {
                    "assignedTo": "reviewer-01"
                }
                """;

        mockMvc.perform(
                        patch(ENDPOINT + "/{caseId}/assignment", caseId)
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(assignmentRequest)
                )
                .andExpect(status().isOk());

        String noteRequest = """
                {
                    "note": "Customer contacted; transaction receipt requested."
                }
                """;

        mockMvc.perform(
                        post(ENDPOINT + "/{caseId}/notes", caseId)
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(noteRequest)
                )
                .andExpect(status().isOk());

        String resolveRequest = """
                {
                    "resolution": "CONFIRMED_LEGITIMATE",
                    "notes": "Supporting evidence confirmed the customer authorised the transaction."
                }
                """;

        MvcResult resolvedResult = mockMvc.perform(
                        post(ENDPOINT + "/{caseId}/resolve", caseId)
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(resolveRequest)
                )
                .andExpect(status().isOk())
                .andReturn();

        JsonNode resolved = readResponse(resolvedResult);
        JsonNode summary = resolved.get("investigationCase");
        assertEquals("RESOLVED", summary.get("status").stringValue());
        assertEquals("CONFIRMED_LEGITIMATE", summary.get("resolution").stringValue());
        assertEquals("reviewer-01", summary.get("assignedTo").stringValue());
        assertEquals(4, resolved.get("events").size());
        assertNotNull(summary.get("resolvedAt"));
    }

    @Test
    void manualCaseCreationRejectsDuplicateAndUnknownDecision() throws Exception {

        Transaction transaction = createTransaction(new BigDecimal("100.00"));
        createAndActivateRuleSet();
        RiskEvaluationReceipt receipt = riskEvaluationService.evaluate(
                transaction.getTransactionId());

        mockMvc.perform(
                        post(ENDPOINT + "/decisions/{decisionId}", receipt.riskDecisionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                )
                .andExpect(status().isCreated());

        mockMvc.perform(
                        post(ENDPOINT + "/decisions/{decisionId}", receipt.riskDecisionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                )
                .andExpect(status().isConflict());

        mockMvc.perform(
                        post(ENDPOINT + "/decisions/{decisionId}", UUID.randomUUID())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                )
                .andExpect(status().isNotFound());
    }

    @Test
    void investigationQueueIsProtectedAndCanBeFilteredByStatus() throws Exception {

        Transaction transaction = createTransaction(new BigDecimal("1500.00"));
        createAndActivateRuleSet();
        riskEvaluationService.evaluate(transaction.getTransactionId());

        MvcResult result = mockMvc.perform(
                        get(ENDPOINT)
                                .param("status", "OPEN")
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                )
                .andExpect(status().isOk())
                .andReturn();

        JsonNode page = readResponse(result);
        assertTrue(page.get("totalElements").longValue() >= 1);
        assertEquals("OPEN", page.get("content").get(0)
                .get("status").stringValue());

        mockMvc.perform(get(ENDPOINT)
                        .with(user("ordinary-user").roles("USER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(ENDPOINT))
                .andExpect(status().isUnauthorized());
    }

    private RuleSetVersion createAndActivateRuleSet() {

        RuleSetVersion ruleSet = ruleSetVersionRepository.saveAndFlush(
                new RuleSetVersion(
                        Math.toIntExact(ruleSetVersionRepository.nextVersionNumber()),
                        "Investigation integration test rule set",
                        "TEST"
                )
        );

        ObjectNode condition = JsonNodeFactory.instance.objectNode();
        condition.put("field", "amount");
        condition.put("operator", "GT");
        condition.put("value", 1000);

        String ruleCode = "INVESTIGATION_" + UUID.randomUUID()
                .toString().replace("-", "").substring(0, 12).toUpperCase();

        riskRuleRepository.saveAndFlush(
                new RiskRule(
                        ruleSet,
                        ruleCode,
                        "Investigation test amount rule",
                        "Rule used by investigation integration tests.",
                        condition,
                        45,
                        true
                )
        );

        ruleSet.publish();
        RuleSetVersion published = ruleSetVersionRepository.saveAndFlush(ruleSet);

        RiskEngineConfiguration configuration = configurationRepository
                .findById(RiskEngineConfiguration.CONFIGURATION_ID)
                .orElseThrow();
        configuration.activate(published);
        configurationRepository.saveAndFlush(configuration);

        return published;
    }

    private Transaction createTransaction(BigDecimal amount) {

        Customer customer = customerRepository.saveAndFlush(
                new Customer("INVESTIGATION-TEST-" + UUID.randomUUID())
        );

        Transaction transaction = new Transaction(
                "INVESTIGATION-IDEMP-" + UUID.randomUUID(),
                "INVESTIGATION-EXT-" + UUID.randomUUID(),
                customer,
                "INVESTIGATION-TOKEN-" + UUID.randomUUID(),
                "INVESTIGATION-DEVICE-" + UUID.randomUUID(),
                "INVESTIGATION-MERCHANT",
                amount,
                "ZAR",
                "ZA",
                TransactionChannel.CARD,
                Instant.parse("2026-11-13T10:15:30.123456Z")
        );

        return transactionRepository.saveAndFlush(transaction);
    }

    private JsonNode readResponse(MvcResult result) throws Exception {
        return objectMapper.readTree(
                result.getResponse().getContentAsString());
    }
}
