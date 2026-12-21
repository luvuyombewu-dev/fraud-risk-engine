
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
import za.co.fraudrisk.risk.domain.RiskEngineConfiguration;
import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.risk.domain.RuleSetVersion;
import za.co.fraudrisk.risk.infrastructure.RiskDecisionRepository;
import za.co.fraudrisk.risk.infrastructure.RiskEngineConfigurationRepository;
import za.co.fraudrisk.risk.infrastructure.RiskRuleRepository;
import za.co.fraudrisk.risk.infrastructure.RuleSetVersionRepository;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionChannel;
import za.co.fraudrisk.transaction.domain.TransactionStatus;
import za.co.fraudrisk.transaction.infrastructure.TransactionRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RiskEvaluationControllerTest {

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
    private RiskEngineConfigurationRepository riskEngineConfigurationRepository;

    @Autowired
    private RiskRuleRepository riskRuleRepository;

    @Autowired
    private RiskDecisionRepository riskDecisionRepository;

    @Test
    void evaluatesTransactionThroughHttpEndpoint() throws Exception {

        RuleSetVersion ruleSet = createPublishedRuleSet(true);

        Transaction transaction = createTransaction(
                new BigDecimal("1500.00")
        );

        MvcResult result = mockMvc.perform(
                        adminPost(
                                "/api/v1/transactions/{transactionId}/evaluate",
                                transaction.getTransactionId()
                        )
                )
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_JSON
                ))
                .andReturn();

        JsonNode response = readResponse(result);

        assertNotNull(response.get("riskDecisionId"));
        assertEquals(
                transaction.getTransactionId().toString(),
                response.get("transactionId").stringValue()
        );
        assertEquals(1, response.get("decisionSequence").intValue());
        assertEquals(
                ruleSet.getRuleSetVersionId().toString(),
                response.get("ruleSetVersionId").stringValue()
        );
        assertEquals(
                ruleSet.getVersionNumber(),
                response.get("ruleSetVersionNumber").intValue()
        );
        assertEquals(45, response.get("riskScore").intValue());
        assertEquals("REVIEW", response.get("outcome").stringValue());

        JsonNode matchedRules = response.get("matchedRules");

        assertEquals(1, matchedRules.size());
        assertEquals(
                "TEST_AMOUNT_RULE",
                matchedRules.get(0).get("ruleCode").stringValue()
        );
        assertEquals(
                45,
                matchedRules.get(0).get("pointsAwarded").intValue()
        );

        Transaction savedTransaction = transactionRepository
                .findById(transaction.getTransactionId())
                .orElseThrow();

        assertEquals(
                TransactionStatus.EVALUATED,
                savedTransaction.getStatus()
        );

        assertEquals(
                1,
                riskDecisionRepository
                        .findByTransaction_TransactionIdOrderByDecisionSequenceDesc(
                                transaction.getTransactionId()
                        )
                        .size()
        );
    }

    @Test
    void rejectsSecondEvaluationWithHttp409() throws Exception {

        createPublishedRuleSet(true);

        Transaction transaction = createTransaction(
                new BigDecimal("1500.00")
        );

        String endpoint =
                "/api/v1/transactions/{transactionId}/evaluate";

        mockMvc.perform(
                        adminPost(endpoint, transaction.getTransactionId())
                )
                .andExpect(status().isOk());

        MvcResult conflictResult = mockMvc.perform(
                        adminPost(endpoint, transaction.getTransactionId())
                )
                .andExpect(status().isConflict())
                .andReturn();

        JsonNode response = readResponse(conflictResult);

        assertEquals(
                "Transaction cannot be evaluated",
                response.get("title").stringValue()
        );
    }

    @Test
    void returnsHttp404ForUnknownTransaction() throws Exception {

        UUID unknownTransactionId = UUID.randomUUID();

        MvcResult result = mockMvc.perform(
                        adminPost(
                                "/api/v1/transactions/{transactionId}/evaluate",
                                unknownTransactionId
                        )
                )
                .andExpect(status().isNotFound())
                .andReturn();

        JsonNode response = readResponse(result);

        assertEquals(
                "Transaction not found",
                response.get("title").stringValue()
        );
    }

    @Test
    void returnsHttp503WhenNoEnabledRulesExist() throws Exception {

        createPublishedRuleSet(false);

        Transaction transaction = createTransaction(
                new BigDecimal("1500.00")
        );

        MvcResult result = mockMvc.perform(
                        adminPost(
                                "/api/v1/transactions/{transactionId}/evaluate",
                                transaction.getTransactionId()
                        )
                )
                .andExpect(status().isServiceUnavailable())
                .andReturn();

        JsonNode response = readResponse(result);

        assertEquals(
                "Risk evaluation unavailable",
                response.get("title").stringValue()
        );

        assertEquals(
                TransactionStatus.RECEIVED,
                transaction.getStatus()
        );
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder adminPost(
            String path,
            Object... uriVariables) {
        return org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .adminPost(path, uriVariables)
                .with(user("risk-admin").roles("RISK_ADMIN"))
                .with(csrf());
    }

    private RuleSetVersion createPublishedRuleSet(boolean enabled) {

        int nextVersion = ruleSetVersionRepository.findAll()
                .stream()
                .mapToInt(RuleSetVersion::getVersionNumber)
                .max()
                .orElse(0) + 1;

        RuleSetVersion ruleSet = ruleSetVersionRepository.saveAndFlush(
                new RuleSetVersion(
                        nextVersion,
                        "Risk evaluation controller integration test",
                        "TEST"
                )
        );

        ObjectNode condition = JsonNodeFactory.instance.objectNode();
        condition.put("field", "amount");
        condition.put("operator", "GT");
        condition.put("value", 1000);

        riskRuleRepository.saveAndFlush(
                new RiskRule(
                        ruleSet,
                        "TEST_AMOUNT_RULE",
                        "Test amount rule",
                        "Controller integration test rule.",
                        condition,
                        45,
                        enabled
                )
        );

        ruleSet.publish();
        RuleSetVersion publishedRuleSet =
                ruleSetVersionRepository.saveAndFlush(ruleSet);

        RiskEngineConfiguration configuration =
                riskEngineConfigurationRepository
                        .findById(RiskEngineConfiguration.CONFIGURATION_ID)
                        .orElseThrow();
        configuration.activate(publishedRuleSet);
        riskEngineConfigurationRepository.saveAndFlush(configuration);

        return publishedRuleSet;
    }

    private Transaction createTransaction(BigDecimal amount) {

        Customer customer = customerRepository.saveAndFlush(
                new Customer("RISK-CONTROLLER-TEST-" + UUID.randomUUID())
        );

        Transaction transaction = new Transaction(
                "RISK-CONTROLLER-IDEMP-" + UUID.randomUUID(),
                "RISK-CONTROLLER-EXT-" + UUID.randomUUID(),
                customer,
                "SYNTHETIC-TOKEN-" + UUID.randomUUID(),
                "DEVICE-" + UUID.randomUUID(),
                "MERCHANT-TEST-001",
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
                result.getResponse().getContentAsString()
        );
    }
}
