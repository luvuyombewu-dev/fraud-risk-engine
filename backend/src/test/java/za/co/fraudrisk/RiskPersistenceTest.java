package za.co.fraudrisk;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import za.co.fraudrisk.customer.domain.Customer;
import za.co.fraudrisk.customer.infrastructure.CustomerRepository;
import za.co.fraudrisk.risk.domain.RiskDecision;
import za.co.fraudrisk.risk.domain.RiskOutcome;
import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.risk.domain.RiskRuleMatch;
import za.co.fraudrisk.risk.domain.RuleSetStatus;
import za.co.fraudrisk.risk.domain.RuleSetVersion;
import za.co.fraudrisk.risk.infrastructure.RiskDecisionRepository;
import za.co.fraudrisk.risk.infrastructure.RiskRuleMatchRepository;
import za.co.fraudrisk.risk.infrastructure.RiskRuleRepository;
import za.co.fraudrisk.risk.infrastructure.RuleSetVersionRepository;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionChannel;
import za.co.fraudrisk.transaction.infrastructure.TransactionRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class RiskPersistenceTest {

    @Autowired
    private RuleSetVersionRepository ruleSetVersionRepository;

    @Autowired
    private RiskRuleRepository riskRuleRepository;

    @Autowired
    private RiskDecisionRepository riskDecisionRepository;

    @Autowired
    private RiskRuleMatchRepository riskRuleMatchRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Test
    void persistsRuleSetLifecycle() {

        RuleSetVersion ruleSet = ruleSetVersionRepository.saveAndFlush(
                new RuleSetVersion(
                        nextVersionNumber(),
                        "Risk persistence lifecycle test",
                        "TEST"
                )
        );

        assertEquals(RuleSetStatus.DRAFT, ruleSet.getStatus());
        assertNotNull(ruleSet.getRuleSetVersionId());

        ruleSet.publish();

        ruleSet = ruleSetVersionRepository.saveAndFlush(ruleSet);

        assertEquals(RuleSetStatus.PUBLISHED, ruleSet.getStatus());
        assertNotNull(ruleSet.getPublishedAt());

        ruleSet.retire();

        ruleSet = ruleSetVersionRepository.saveAndFlush(ruleSet);

        RuleSetVersion reloaded = ruleSetVersionRepository
                .findById(ruleSet.getRuleSetVersionId())
                .orElseThrow();

        assertEquals(RuleSetStatus.RETIRED, reloaded.getStatus());
        assertNotNull(reloaded.getPublishedAt());

        assertThrows(
                IllegalStateException.class,
                reloaded::publish
        );
    }

    @Test
    void persistsAndRetrievesJsonbRiskRuleConfiguration() {

        RuleSetVersion ruleSet = ruleSetVersionRepository.saveAndFlush(
                new RuleSetVersion(
                        nextVersionNumber(),
                        "JSONB persistence test",
                        "TEST"
                )
        );

        ObjectNode condition = amountGreaterThan(10000);

        RiskRule enabledRule = riskRuleRepository.saveAndFlush(
                new RiskRule(
                        ruleSet,
                        "HIGH_AMOUNT",
                        "High transaction amount",
                        "Matches transactions above the configured amount.",
                        condition,
                        40,
                        true
                )
        );

        riskRuleRepository.saveAndFlush(
                new RiskRule(
                        ruleSet,
                        "DISABLED_TEST",
                        "Disabled test rule",
                        "This rule must not appear in enabled rule queries.",
                        amountGreaterThan(5000),
                        20,
                        false
                )
        );

        RiskRule reloaded = riskRuleRepository
                .findById(enabledRule.getRiskRuleId())
                .orElseThrow();

        assertEquals("HIGH_AMOUNT", reloaded.getRuleCode());
        assertEquals(40, reloaded.getScore());
        assertTrue(reloaded.isEnabled());
        assertEquals(condition, reloaded.getConditionConfig());

        List<RiskRule> enabledRules = riskRuleRepository
                .findByRuleSetVersionAndEnabledTrueOrderByRuleCodeAsc(ruleSet);

        assertEquals(1, enabledRules.size());
        assertEquals("HIGH_AMOUNT", enabledRules.get(0).getRuleCode());
    }

    @Test
    void persistsRiskDecisionAndMatchedRule() {

        RuleSetVersion ruleSet = ruleSetVersionRepository.saveAndFlush(
                new RuleSetVersion(
                        nextVersionNumber(),
                        "Risk decision persistence test",
                        "TEST"
                )
        );

        RiskRule riskRule = riskRuleRepository.saveAndFlush(
                new RiskRule(
                        ruleSet,
                        "HIGH_AMOUNT",
                        "High transaction amount",
                        "Synthetic test rule.",
                        amountGreaterThan(10000),
                        35,
                        true
                )
        );

        ruleSet.publish();
        ruleSet = ruleSetVersionRepository.saveAndFlush(ruleSet);

        Transaction transaction = createTransaction();

        ObjectNode decisionExplanation =
                JsonNodeFactory.instance.objectNode();

        decisionExplanation.put(
                "summary",
                "A configured test rule matched."
        );
        decisionExplanation.put("matchedRuleCount", 1);
        decisionExplanation.put("scoringMethod", "SUM_CAPPED_AT_100");

        RiskDecision decision = riskDecisionRepository.saveAndFlush(
                new RiskDecision(
                        transaction,
                        1,
                        ruleSet,
                        35,
                        RiskOutcome.REVIEW,
                        decisionExplanation
                )
        );

        RiskRuleMatch match = riskRuleMatchRepository.saveAndFlush(
                new RiskRuleMatch(
                        decision,
                        riskRule,
                        35,
                        "Transaction amount exceeded the configured threshold."
                )
        );

        RiskDecision reloadedDecision = riskDecisionRepository
                .findFirstByTransaction_TransactionIdOrderByDecisionSequenceDesc(
                        transaction.getTransactionId()
                )
                .orElseThrow();

        List<RiskRuleMatch> matches = riskRuleMatchRepository
                .findByRiskDecisionOrderByCreatedAtAsc(reloadedDecision);

        assertNotNull(reloadedDecision.getRiskDecisionId());
        assertEquals(1, reloadedDecision.getDecisionSequence());
        assertEquals(35, reloadedDecision.getRiskScore());
        assertEquals(RiskOutcome.REVIEW, reloadedDecision.getOutcome());
        assertEquals(
                decisionExplanation,
                reloadedDecision.getExplanation()
        );

        assertEquals(1, matches.size());
        assertEquals(match.getRiskRuleMatchId(),
                matches.get(0).getRiskRuleMatchId());
        assertEquals("HIGH_AMOUNT",
                matches.get(0).getRuleCodeSnapshot());
        assertEquals(35, matches.get(0).getPointsAwarded());
        assertTrue(matches.get(0).getExplanation().contains("threshold"));
    }

    private int nextVersionNumber() {

        int candidate;

        do {
            candidate = UUID.randomUUID().hashCode() & Integer.MAX_VALUE;
        } while (
                candidate == 0
                || ruleSetVersionRepository
                        .findByVersionNumber(candidate)
                        .isPresent()
        );

        return candidate;
    }

    private ObjectNode amountGreaterThan(long amount) {

        ObjectNode condition = JsonNodeFactory.instance.objectNode();

        condition.put("field", "amount");
        condition.put("operator", "GT");
        condition.put("value", amount);

        return condition;
    }

    private Transaction createTransaction() {

        Customer customer = customerRepository.saveAndFlush(
                new Customer("RISK-TEST-CUSTOMER-" + UUID.randomUUID())
        );

        Transaction transaction = new Transaction(
                "RISK-TEST-IDEMP-" + UUID.randomUUID(),
                "RISK-TEST-EXT-" + UUID.randomUUID(),
                customer,
                "SYNTHETIC-TOKEN-" + UUID.randomUUID(),
                "DEVICE-TEST-" + UUID.randomUUID(),
                "MERCHANT-TEST-001",
                new BigDecimal("725.5000"),
                "ZAR",
                "ZA",
                TransactionChannel.CARD,
                Instant.parse("2026-11-12T10:15:30.123456Z")
        );

        return transactionRepository.saveAndFlush(transaction);
    }
}
