package za.co.fraudrisk;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import za.co.fraudrisk.customer.domain.Customer;
import za.co.fraudrisk.customer.infrastructure.CustomerRepository;
import za.co.fraudrisk.investigation.domain.InvestigationCase;
import za.co.fraudrisk.investigation.domain.InvestigationCaseStatus;
import za.co.fraudrisk.investigation.infrastructure.InvestigationCaseRepository;
import za.co.fraudrisk.messaging.application.TransactionCreatedEventConsumer;
import za.co.fraudrisk.messaging.domain.OutboxEvent;
import za.co.fraudrisk.messaging.infrastructure.OutboxEventRepository;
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
import za.co.fraudrisk.transaction.application.CreateTransactionCommand;
import za.co.fraudrisk.transaction.application.TransactionService;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionChannel;
import za.co.fraudrisk.transaction.domain.TransactionStatus;
import za.co.fraudrisk.transaction.infrastructure.TransactionRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercises the committed transaction-outbox-Kafka-risk-evaluation path against
 * the configured PostgreSQL, Redis, and Kafka services.
 */
@SpringBootTest(properties = {
        "fraud-risk.messaging.outbox-poll-delay-ms=250",
        "fraud-risk.messaging.outbox-initial-delay-ms=250"
})
class TransactionOutboxKafkaEndToEndTest {

    private static final Duration EVALUATION_TIMEOUT = Duration.ofSeconds(60);
    private static final String EVENT_TYPE = "TRANSACTION_CREATED";

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private RuleSetVersionRepository ruleSetVersionRepository;

    @Autowired
    private RiskRuleRepository riskRuleRepository;

    @Autowired
    private RiskEngineConfigurationRepository configurationRepository;

    @Autowired
    private RiskDecisionRepository riskDecisionRepository;

    @Autowired
    private RiskRuleMatchRepository riskRuleMatchRepository;

    @Autowired
    private InvestigationCaseRepository investigationCaseRepository;

    @Autowired
    private TransactionCreatedEventConsumer eventConsumer;

    @Test
    @Timeout(90)
    void publishesOutboxEventEvaluatesTransactionAndIgnoresDuplicateDelivery()
            throws Exception {

        UUID previousActiveRuleSetId = currentActiveRuleSetId();

        try {
            createAndActivateReviewRuleSet();

            Customer customer = customerRepository.saveAndFlush(
                    new Customer("OUTBOX-E2E-" + UUID.randomUUID())
            );

            Transaction transaction = transactionService.create(
                    "OUTBOX-E2E-IDEMP-" + UUID.randomUUID(),
                    createCommand(customer.getCustomerId())
            );

            assertEquals(TransactionStatus.RECEIVED, transaction.getStatus());
            assertEquals(1, outboxEventRepository.countByAggregateIdAndEventType(
                    transaction.getTransactionId(), EVENT_TYPE));

            OutboxEvent outboxEvent = findOutboxEvent(transaction.getTransactionId());
            awaitEvaluation(transaction.getTransactionId(), outboxEvent.getEventId());

            OutboxEvent publishedEvent = outboxEventRepository
                    .findById(outboxEvent.getEventId())
                    .orElseThrow();
            assertNotNull(publishedEvent.getPublishedAt(),
                    "The scheduler must publish the committed outbox event to Kafka.");
            Transaction evaluatedTransaction = transactionRepository
                    .findById(transaction.getTransactionId())
                    .orElseThrow();
            assertEquals(TransactionStatus.EVALUATED, evaluatedTransaction.getStatus());

            List<RiskDecision> decisions = riskDecisionRepository
                    .findByTransaction_TransactionIdOrderByDecisionSequenceDesc(
                            transaction.getTransactionId());
            assertEquals(1, decisions.size(),
                    "One Kafka event must create exactly one risk decision.");

            RiskDecision decision = decisions.get(0);
            assertEquals(45, decision.getRiskScore());
            assertEquals(RiskOutcome.REVIEW, decision.getOutcome());

            List<RiskRuleMatch> matches = riskRuleMatchRepository
                    .findByRiskDecisionOrderByCreatedAtAsc(decision);
            assertEquals(1, matches.size());
            assertEquals(45, matches.get(0).getPointsAwarded());

            InvestigationCase investigationCase = investigationCaseRepository
                    .findByRiskDecision_RiskDecisionId(decision.getRiskDecisionId())
                    .orElseThrow();
            assertEquals(InvestigationCaseStatus.OPEN, investigationCase.getStatus());

            // Deliver the same persisted event payload again. The consumer must
            // recognize that the transaction is already evaluated and do nothing.
            eventConsumer.consume(publishedEvent.getPayload());

            assertEquals(1, riskDecisionRepository
                    .findByTransaction_TransactionIdOrderByDecisionSequenceDesc(
                            transaction.getTransactionId()).size());
            assertTrue(investigationCaseRepository
                    .findByRiskDecision_RiskDecisionId(decision.getRiskDecisionId())
                    .isPresent());
        } finally {
            restoreActiveRuleSet(previousActiveRuleSetId);
        }
    }

    private void createAndActivateReviewRuleSet() {

        RuleSetVersion ruleSet = ruleSetVersionRepository.saveAndFlush(
                new RuleSetVersion(
                        Math.toIntExact(ruleSetVersionRepository.nextVersionNumber()),
                        "Outbox Kafka end-to-end test rule set",
                        "TEST"
                )
        );

        ObjectNode condition = JsonNodeFactory.instance.objectNode();
        condition.put("field", "amount");
        condition.put("operator", "GT");
        condition.put("value", 1000);

        String ruleCode = "OUTBOX_E2E_" + UUID.randomUUID()
                .toString().replace("-", "").substring(0, 12).toUpperCase();

        riskRuleRepository.saveAndFlush(
                new RiskRule(
                        ruleSet,
                        ruleCode,
                        "Outbox end-to-end amount rule",
                        "Matches the synthetic transaction created by the Kafka end-to-end test.",
                        condition,
                        45,
                        true
                )
        );

        ruleSet.publish();
        RuleSetVersion publishedRuleSet = ruleSetVersionRepository.saveAndFlush(ruleSet);

        RiskEngineConfiguration configuration = configurationRepository
                .findById(RiskEngineConfiguration.CONFIGURATION_ID)
                .orElseThrow();
        configuration.activate(publishedRuleSet);
        configurationRepository.saveAndFlush(configuration);
    }

    private UUID currentActiveRuleSetId() {
        RiskEngineConfiguration configuration = configurationRepository
                .findById(RiskEngineConfiguration.CONFIGURATION_ID)
                .orElseThrow();

        return configuration.getActiveRuleSetVersion() == null
                ? null
                : configuration.getActiveRuleSetVersion().getRuleSetVersionId();
    }

    private void restoreActiveRuleSet(UUID previousActiveRuleSetId) {
        RiskEngineConfiguration configuration = configurationRepository
                .findById(RiskEngineConfiguration.CONFIGURATION_ID)
                .orElseThrow();

        if (previousActiveRuleSetId == null) {
            configuration.clearActiveRuleSet();
        } else {
            RuleSetVersion previousRuleSet = ruleSetVersionRepository
                    .findById(previousActiveRuleSetId)
                    .orElseThrow();
            configuration.activate(previousRuleSet);
        }

        configurationRepository.saveAndFlush(configuration);
    }

    private CreateTransactionCommand createCommand(UUID customerId) {
        return new CreateTransactionCommand(
                customerId,
                "OUTBOX-E2E-EXT-" + UUID.randomUUID(),
                "OUTBOX-E2E-TOKEN-" + UUID.randomUUID(),
                "OUTBOX-E2E-DEVICE-" + UUID.randomUUID(),
                "OUTBOX-E2E-MERCHANT",
                new BigDecimal("1500.00"),
                "ZAR",
                "ZA",
                TransactionChannel.CARD,
                Instant.now()
        );
    }

    private OutboxEvent findOutboxEvent(UUID transactionId) {
        return outboxEventRepository.findAll().stream()
                .filter(event -> transactionId.equals(event.getAggregateId()))
                .filter(event -> EVENT_TYPE.equals(event.getEventType()))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "No transaction-created outbox event was persisted."));
    }

    private void awaitEvaluation(UUID transactionId, UUID eventId)
            throws InterruptedException {

        long deadline = System.nanoTime() + EVALUATION_TIMEOUT.toNanos();
        while (System.nanoTime() < deadline) {
            Transaction transaction = transactionRepository.findById(transactionId)
                    .orElseThrow();
            OutboxEvent event = outboxEventRepository.findById(eventId)
                    .orElseThrow();

            if (transaction.getStatus() == TransactionStatus.EVALUATED
                    && event.getPublishedAt() != null) {
                return;
            }

            Thread.sleep(200);
        }

        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow();
        OutboxEvent event = outboxEventRepository.findById(eventId)
                .orElseThrow();
        throw new AssertionError(
                "Timed out waiting for the Kafka risk evaluation. Transaction status: "
                        + transaction.getStatus()
                        + "; outbox published: " + (event.getPublishedAt() != null)
                        + "; outbox attempts: " + event.getAttemptCount()
                        + "; last error: " + event.getLastError());
    }
}
