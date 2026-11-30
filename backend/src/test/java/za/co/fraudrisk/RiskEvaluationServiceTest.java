package za.co.fraudrisk;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import za.co.fraudrisk.customer.domain.Customer;
import za.co.fraudrisk.customer.infrastructure.CustomerRepository;
import za.co.fraudrisk.risk.application.InvalidRiskRuleException;
import za.co.fraudrisk.risk.application.NoEnabledRiskRulesException;
import za.co.fraudrisk.risk.application.NoPublishedRuleSetException;
import za.co.fraudrisk.risk.application.RiskEvaluationReceipt;
import za.co.fraudrisk.risk.application.RiskEvaluationService;
import za.co.fraudrisk.risk.application.TransactionAlreadyEvaluatedException;
import za.co.fraudrisk.risk.domain.RiskDecision;
import za.co.fraudrisk.risk.domain.RiskEngineConfiguration;
import za.co.fraudrisk.risk.domain.RiskOutcome;
import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.risk.domain.RiskRuleMatch;
import za.co.fraudrisk.risk.domain.RuleSetVersion;
import za.co.fraudrisk.risk.infrastructure.RiskDecisionRepository;
import za.co.fraudrisk.risk.infrastructure.RiskEngineConfigurationRepository;
import za.co.fraudrisk.risk.infrastructure.RiskRuleMatchRepository;
import za.co.fraudrisk.risk.infrastructure.RiskRuleRepository;
import za.co.fraudrisk.risk.infrastructure.RuleSetVersionRepository;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionChannel;
import za.co.fraudrisk.transaction.domain.TransactionStatus;
import za.co.fraudrisk.transaction.infrastructure.TransactionRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class RiskEvaluationServiceTest {

    @Autowired
    private RiskEvaluationService riskEvaluationService;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private RuleSetVersionRepository ruleSetVersionRepository;

    @Autowired
    private RiskEngineConfigurationRepository riskEngineConfigurationRepository;

    @Autowired
    private RiskRuleRepository riskRuleRepository;

    @Autowired
    private RiskDecisionRepository riskDecisionRepository;

    @Autowired
    private RiskRuleMatchRepository riskRuleMatchRepository;

    @Test
    void evaluatesTransactionAndPersistsDecisionAndMatches() {

        RuleSetVersion ruleSet = createPublishedRuleSet(
                "amount",
                "GT",
                1000,
                45,
                true
        );

        Transaction transaction = createTransaction(
                new BigDecimal("1500.00")
        );

        RiskEvaluationReceipt receipt = riskEvaluationService.evaluate(
                transaction.getTransactionId()
        );

        assertNotNull(receipt.riskDecisionId());
        assertEquals(transaction.getTransactionId(), receipt.transactionId());
        assertEquals(ruleSet.getRuleSetVersionId(), receipt.ruleSetVersionId());
        assertEquals(ruleSet.getVersionNumber(), receipt.ruleSetVersionNumber());
        assertEquals(1, receipt.decisionSequence());
        assertEquals(45, receipt.riskScore());
        assertEquals(RiskOutcome.REVIEW, receipt.outcome());

        assertEquals(1, receipt.matchedRules().size());
        assertEquals("TEST_AMOUNT_RULE",
                receipt.matchedRules().get(0).ruleCode());
        assertEquals(45, receipt.matchedRules().get(0).pointsAwarded());

        Transaction reloadedTransaction = transactionRepository
                .findById(transaction.getTransactionId())
                .orElseThrow();

        assertEquals(
                TransactionStatus.EVALUATED,
                reloadedTransaction.getStatus()
        );

        RiskDecision decision = riskDecisionRepository
                .findById(receipt.riskDecisionId())
                .orElseThrow();

        assertEquals(45, decision.getRiskScore());
        assertEquals(RiskOutcome.REVIEW, decision.getOutcome());

        assertEquals(
                "SUM_CAPPED_AT_100",
                decision.getExplanation().get("scoringMethod").stringValue()
        );

        var matches = riskRuleMatchRepository
                .findByRiskDecisionOrderByCreatedAtAsc(decision);

        assertEquals(1, matches.size());
        assertEquals("TEST_AMOUNT_RULE",
                matches.get(0).getRuleCodeSnapshot());
        assertEquals(45, matches.get(0).getPointsAwarded());
    }

    @Test
    void rejectsAlreadyEvaluatedTransaction() {

        createPublishedRuleSet(
                "amount",
                "GT",
                100,
                35,
                true
        );

        Transaction transaction = createTransaction(
                new BigDecimal("500.00")
        );

        riskEvaluationService.evaluate(transaction.getTransactionId());

        assertThrows(
                TransactionAlreadyEvaluatedException.class,
                () -> riskEvaluationService.evaluate(
                        transaction.getTransactionId()
                )
        );
    }

    @Test
    void rejectsEvaluationWhenNoPublishedRuleSetExists() {

        RiskEngineConfiguration configuration =
                riskEngineConfigurationRepository
                        .findById(RiskEngineConfiguration.CONFIGURATION_ID)
                        .orElseThrow();
        configuration.clearActiveRuleSet();
        riskEngineConfigurationRepository.saveAndFlush(configuration);

        Transaction transaction = createTransaction(
                new BigDecimal("500.00")
        );

        assertThrows(
                NoPublishedRuleSetException.class,
                () -> riskEvaluationService.evaluate(
                        transaction.getTransactionId()
                )
        );

        assertEquals(
                TransactionStatus.RECEIVED,
                transaction.getStatus()
        );
    }

    @Test
    void rejectsPublishedRuleSetWithoutEnabledRules() {

        createPublishedRuleSet(
                "amount",
                "GT",
                100,
                35,
                false
        );

        Transaction transaction = createTransaction(
                new BigDecimal("500.00")
        );

        assertThrows(
                NoEnabledRiskRulesException.class,
                () -> riskEvaluationService.evaluate(
                        transaction.getTransactionId()
                )
        );

        assertEquals(
                TransactionStatus.RECEIVED,
                transaction.getStatus()
        );
    }

    @Test
    void rollsBackWhenPublishedRuleConfigurationIsInvalid() {

        RuleSetVersion ruleSet = createPublishedRuleSet(
                "accountNumber",
                "EQ",
                0,
                50,
                true
        );

        Transaction transaction = createTransaction(
                new BigDecimal("500.00")
        );

        assertThrows(
                InvalidRiskRuleException.class,
                () -> riskEvaluationService.evaluate(
                        transaction.getTransactionId()
                )
        );

        assertEquals(
                TransactionStatus.RECEIVED,
                transaction.getStatus()
        );

        assertTrue(
                riskDecisionRepository
                        .findByTransaction_TransactionIdOrderByDecisionSequenceDesc(
                                transaction.getTransactionId()
                        )
                        .isEmpty()
        );

        assertEquals(
                ruleSet.getRuleSetVersionId(),
                riskEngineConfigurationRepository
                        .findById(RiskEngineConfiguration.CONFIGURATION_ID)
                        .orElseThrow()
                        .getActiveRuleSetVersion()
                        .getRuleSetVersionId()
        );
    }

    private RuleSetVersion createPublishedRuleSet(
            String field,
            String operator,
            long value,
            int score,
            boolean enabled) {

        int nextVersion = ruleSetVersionRepository.findAll()
                .stream()
                .mapToInt(RuleSetVersion::getVersionNumber)
                .max()
                .orElse(0) + 1;

        RuleSetVersion ruleSet = ruleSetVersionRepository.saveAndFlush(
                new RuleSetVersion(
                        nextVersion,
                        "Risk evaluation service integration test",
                        "TEST"
                )
        );

        ObjectNode condition = JsonNodeFactory.instance.objectNode();
        condition.put("field", field);
        condition.put("operator", operator);

        if ("amount".equals(field)) {
            condition.put("value", value);
        } else {
            condition.put("value", "INVALID-TEST-VALUE");
        }

        riskRuleRepository.saveAndFlush(
                new RiskRule(
                        ruleSet,
                        "TEST_AMOUNT_RULE",
                        "Test amount rule",
                        "Risk evaluation service test rule.",
                        condition,
                        score,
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
                new Customer("RISK-SERVICE-TEST-" + UUID.randomUUID())
        );

        Transaction transaction = new Transaction(
                "RISK-SERVICE-IDEMP-" + UUID.randomUUID(),
                "RISK-SERVICE-EXT-" + UUID.randomUUID(),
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
}
