package za.co.fraudrisk;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import za.co.fraudrisk.customer.domain.Customer;
import za.co.fraudrisk.customer.infrastructure.CustomerRepository;
import za.co.fraudrisk.investigation.domain.InvestigationCase;
import za.co.fraudrisk.investigation.domain.InvestigationCaseStatus;
import za.co.fraudrisk.investigation.infrastructure.InvestigationCaseRepository;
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
 * Exercises customer transaction-count velocity through the real outbox,
 * Kafka listener, PostgreSQL, and Redis services.
 */
@SpringBootTest(properties = {
        "fraud-risk.messaging.outbox-poll-delay-ms=250",
        "fraud-risk.messaging.outbox-initial-delay-ms=250"
})
class VelocityRiskKafkaEndToEndTest {

    private static final Duration EVALUATION_TIMEOUT = Duration.ofSeconds(60);
    private static final String EVENT_TYPE = "TRANSACTION_CREATED";
    private static final String REDIS_KEY_PREFIX = "fraud-risk:velocity:v4:";
    private static final long VELOCITY_WINDOW_SECONDS = 3_600L;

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
    private StringRedisTemplate redisTemplate;

    @Test
    @Timeout(120)
    void evaluatesCustomerVelocityAcrossTwoCommittedKafkaTransactions() throws Exception {
        UUID previousActiveRuleSetId = currentActiveRuleSetId();
        List<String> redisKeysToDelete = new ArrayList<>();

        try {
            String ruleCode = createAndActivateVelocityRuleSet();

            Customer customer = customerRepository.saveAndFlush(
                    new Customer("VELOCITY-E2E-" + UUID.randomUUID()));

            String firstInstrument = "VELOCITY-E2E-INSTRUMENT-1-" + UUID.randomUUID();
            String firstDevice = "VELOCITY-E2E-DEVICE-1-" + UUID.randomUUID();
            String secondInstrument = "VELOCITY-E2E-INSTRUMENT-2-" + UUID.randomUUID();
            String secondDevice = "VELOCITY-E2E-DEVICE-2-" + UUID.randomUUID();

            redisKeysToDelete.add(redisKey("customer", customer.getCustomerId().toString()));
            redisKeysToDelete.add(redisKey("instrument", firstInstrument));
            redisKeysToDelete.add(redisKey("device", firstDevice));
            redisKeysToDelete.add(redisKey("instrument", secondInstrument));
            redisKeysToDelete.add(redisKey("device", secondDevice));

            Transaction first = transactionService.create(
                    "VELOCITY-E2E-IDEMP-1-" + UUID.randomUUID(),
                    createCommand(customer.getCustomerId(), firstInstrument, firstDevice));
            OutboxEvent firstOutboxEvent = findOutboxEvent(first.getTransactionId());
            awaitEvaluation(first.getTransactionId(), firstOutboxEvent.getEventId());

            RiskDecision firstDecision = onlyDecisionFor(first.getTransactionId());
            assertEquals(RiskOutcome.PASS, firstDecision.getOutcome(),
                    "The first transaction must have a customer velocity count of one.");
            assertEquals(0, firstDecision.getRiskScore());
            assertTrue(riskRuleMatchRepository
                    .findByRiskDecisionOrderByCreatedAtAsc(firstDecision).isEmpty());
            assertTrue(investigationCaseRepository
                    .findByRiskDecision_RiskDecisionId(firstDecision.getRiskDecisionId())
                    .isEmpty());

            assertRedisCustomerIndexContains(customer.getCustomerId(), first.getTransactionId());

            Transaction second = transactionService.create(
                    "VELOCITY-E2E-IDEMP-2-" + UUID.randomUUID(),
                    createCommand(customer.getCustomerId(), secondInstrument, secondDevice));
            OutboxEvent secondOutboxEvent = findOutboxEvent(second.getTransactionId());

            // The AFTER_COMMIT listener must have indexed the second transaction
            // before Kafka evaluates it. This proves the next evaluation can use Redis.
            assertRedisCustomerIndexContains(
                    customer.getCustomerId(), first.getTransactionId(), second.getTransactionId());

            awaitEvaluation(second.getTransactionId(), secondOutboxEvent.getEventId());

            RiskDecision secondDecision = onlyDecisionFor(second.getTransactionId());
            assertEquals(RiskOutcome.REVIEW, secondDecision.getOutcome(),
                    "The second transaction must have a customer velocity count of two.");
            assertEquals(45, secondDecision.getRiskScore());

            List<RiskRuleMatch> matches = riskRuleMatchRepository
                    .findByRiskDecisionOrderByCreatedAtAsc(secondDecision);
            assertEquals(1, matches.size());
            assertEquals(ruleCode, matches.get(0).getRuleCodeSnapshot());
            assertEquals(45, matches.get(0).getPointsAwarded());

            InvestigationCase investigationCase = investigationCaseRepository
                    .findByRiskDecision_RiskDecisionId(secondDecision.getRiskDecisionId())
                    .orElseThrow();
            assertEquals(InvestigationCaseStatus.OPEN, investigationCase.getStatus());
        } finally {
            restoreActiveRuleSet(previousActiveRuleSetId);
            try {
                if (!redisKeysToDelete.isEmpty()) {
                    redisTemplate.delete(redisKeysToDelete);
                }
            } catch (RuntimeException ignored) {
                // Test data keys have a bounded TTL; cleanup must not hide test results.
            }
        }
    }

    private String createAndActivateVelocityRuleSet() {
        RuleSetVersion ruleSet = ruleSetVersionRepository.saveAndFlush(
                new RuleSetVersion(
                        Math.toIntExact(ruleSetVersionRepository.nextVersionNumber()),
                        "Customer velocity Kafka end-to-end test rule set",
                        "TEST"));

        ObjectNode condition = JsonNodeFactory.instance.objectNode();
        condition.put("field", "customerTransactionCount");
        condition.put("operator", "GT");
        condition.put("value", 1);
        condition.put("windowSeconds", VELOCITY_WINDOW_SECONDS);

        String ruleCode = "VELOCITY_E2E_" + UUID.randomUUID()
                .toString().replace("-", "").substring(0, 12).toUpperCase();

        riskRuleRepository.saveAndFlush(
                new RiskRule(
                        ruleSet,
                        ruleCode,
                        "Customer transaction velocity rule",
                        "Reviews a customer's second transaction within the configured window.",
                        condition,
                        45,
                        true));

        ruleSet.publish();
        RuleSetVersion publishedRuleSet = ruleSetVersionRepository.saveAndFlush(ruleSet);

        RiskEngineConfiguration configuration = configurationRepository
                .findById(RiskEngineConfiguration.CONFIGURATION_ID)
                .orElseThrow();
        configuration.activate(publishedRuleSet);
        configurationRepository.saveAndFlush(configuration);

        return ruleCode;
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

    private CreateTransactionCommand createCommand(
            UUID customerId,
            String instrumentToken,
            String deviceFingerprint) {
        return new CreateTransactionCommand(
                customerId,
                "VELOCITY-E2E-EXT-" + UUID.randomUUID(),
                instrumentToken,
                deviceFingerprint,
                "VELOCITY-E2E-MERCHANT",
                new BigDecimal("1500.00"),
                "ZAR",
                "ZA",
                TransactionChannel.CARD,
                Instant.now());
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
            OutboxEvent event = outboxEventRepository.findById(eventId).orElseThrow();

            if (transaction.getStatus() == TransactionStatus.EVALUATED
                    && event.getPublishedAt() != null) {
                return;
            }

            Thread.sleep(200);
        }

        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow();
        OutboxEvent event = outboxEventRepository.findById(eventId).orElseThrow();
        throw new AssertionError(
                "Timed out waiting for velocity Kafka evaluation. Transaction status: "
                        + transaction.getStatus()
                        + "; outbox published: " + (event.getPublishedAt() != null)
                        + "; outbox attempts: " + event.getAttemptCount()
                        + "; last error: " + event.getLastError());
    }

    private RiskDecision onlyDecisionFor(UUID transactionId) {
        List<RiskDecision> decisions = riskDecisionRepository
                .findByTransaction_TransactionIdOrderByDecisionSequenceDesc(transactionId);
        assertEquals(1, decisions.size(),
                "Each transaction must produce exactly one risk decision.");
        return decisions.get(0);
    }

    private void assertRedisCustomerIndexContains(
            UUID customerId,
            UUID... transactionIds) {
        String key = redisKey("customer", customerId.toString());
        Set<String> members = redisTemplate.opsForZSet().rangeByScore(
                key, 0D, Instant.now().toEpochMilli());

        assertNotNull(members, "Redis must return the customer's sorted-set members.");
        assertEquals(transactionIds.length, members.size(),
                "The customer Redis index must contain exactly the test transactions.");

        for (UUID transactionId : transactionIds) {
            assertTrue(members.stream().anyMatch(
                    member -> member.startsWith(transactionId + "|")),
                    "Redis index is missing transaction " + transactionId);
        }
    }

    private String redisKey(String scope, String identifier) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(identifier.getBytes(StandardCharsets.UTF_8));
            return REDIS_KEY_PREFIX + scope + ":" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }
}
