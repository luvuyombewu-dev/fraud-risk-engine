
package za.co.fraudrisk;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import za.co.fraudrisk.customer.domain.Customer;
import za.co.fraudrisk.customer.infrastructure.CustomerRepository;
import za.co.fraudrisk.investigation.infrastructure.InvestigationCaseEventRepository;
import za.co.fraudrisk.investigation.infrastructure.InvestigationCaseRepository;
import za.co.fraudrisk.risk.application.RiskEvaluationReceipt;
import za.co.fraudrisk.risk.application.RiskEvaluationService;
import za.co.fraudrisk.risk.application.TransactionAlreadyEvaluatedException;
import za.co.fraudrisk.risk.domain.RiskDecision;
import za.co.fraudrisk.risk.domain.RiskEngineConfiguration;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class RiskEvaluationConcurrencyTest {

    @Autowired
    private RiskEvaluationService riskEvaluationService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private RuleSetVersionRepository ruleSetVersionRepository;

    @Autowired
    private RiskRuleRepository riskRuleRepository;

    @Autowired
    private RiskEngineConfigurationRepository riskEngineConfigurationRepository;

    @Autowired
    private RiskDecisionRepository riskDecisionRepository;

    @Autowired
    private RiskRuleMatchRepository riskRuleMatchRepository;

    @Autowired
    private InvestigationCaseRepository investigationCaseRepository;

    @Autowired
    private InvestigationCaseEventRepository investigationCaseEventRepository;

    @Test
    void concurrentEvaluationCreatesOnlyOneRiskDecision() throws Exception {

        TransactionTemplate transactionTemplate =
                new TransactionTemplate(transactionManager);

        Fixture fixture = createCommittedFixture(transactionTemplate);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try {

            Future<AttemptResult> firstFuture = executor.submit(
                    () -> evaluateConcurrently(
                            fixture.transactionId(),
                            ready,
                            start
                    )
            );

            Future<AttemptResult> secondFuture = executor.submit(
                    () -> evaluateConcurrently(
                            fixture.transactionId(),
                            ready,
                            start
                    )
            );

            assertTrue(
                    ready.await(10, TimeUnit.SECONDS),
                    "Both evaluation threads must be ready."
            );

            start.countDown();

            AttemptResult first = firstFuture.get(30, TimeUnit.SECONDS);
            AttemptResult second = secondFuture.get(30, TimeUnit.SECONDS);

            List<AttemptResult> results = List.of(first, second);

            long successfulEvaluations = results.stream()
                    .filter(result -> result.receipt() != null)
                    .count();

            long rejectedEvaluations = results.stream()
                    .filter(AttemptResult::alreadyEvaluated)
                    .count();

            assertEquals(
                    1L,
                    successfulEvaluations,
                    "Exactly one evaluation must succeed."
            );

            assertEquals(
                    1L,
                    rejectedEvaluations,
                    "The competing evaluation must be rejected."
            );

            AttemptResult successfulResult = results.stream()
                    .filter(result -> result.receipt() != null)
                    .findFirst()
                    .orElseThrow();

            assertNotNull(successfulResult.receipt().riskDecisionId());
            assertEquals(45, successfulResult.receipt().riskScore());

            Integer persistedDecisionCount = transactionTemplate.execute(
                    status -> {

                        Transaction savedTransaction = transactionRepository
                                .findById(fixture.transactionId())
                                .orElseThrow();

                        assertEquals(
                                TransactionStatus.EVALUATED,
                                savedTransaction.getStatus()
                        );

                        List<RiskDecision> decisions =
                                riskDecisionRepository
                                        .findByTransaction_TransactionIdOrderByDecisionSequenceDesc(
                                                fixture.transactionId()
                                        );

                        assertEquals(1, decisions.size());

                        List<RiskRuleMatch> matches =
                                riskRuleMatchRepository
                                        .findByRiskDecisionOrderByCreatedAtAsc(
                                                decisions.get(0)
                                        );

                        assertEquals(1, matches.size());

                        return decisions.size();
                    }
            );

            assertNotNull(persistedDecisionCount);
            assertEquals(1, persistedDecisionCount);

        } finally {

            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);

            deleteFixture(transactionTemplate, fixture);
        }
    }

    private AttemptResult evaluateConcurrently(
            UUID transactionId,
            CountDownLatch ready,
            CountDownLatch start) throws InterruptedException {

        ready.countDown();

        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException(
                    "Concurrent evaluation start signal timed out."
            );
        }

        try {

            RiskEvaluationReceipt receipt =
                    riskEvaluationService.evaluate(transactionId);

            return new AttemptResult(receipt, false);

        } catch (TransactionAlreadyEvaluatedException exception) {

            return new AttemptResult(null, true);
        }
    }

    private Fixture createCommittedFixture(
            TransactionTemplate transactionTemplate) {

        Fixture fixture = transactionTemplate.execute(status -> {

            Customer customer = customerRepository.saveAndFlush(
                    new Customer(
                            "RISK-CONCURRENCY-TEST-" + UUID.randomUUID()
                    )
            );

            Transaction transaction = transactionRepository.saveAndFlush(
                    new Transaction(
                            "RISK-CONCURRENCY-IDEMP-" + UUID.randomUUID(),
                            "RISK-CONCURRENCY-EXT-" + UUID.randomUUID(),
                            customer,
                            "SYNTHETIC-TOKEN-" + UUID.randomUUID(),
                            "DEVICE-" + UUID.randomUUID(),
                            "MERCHANT-TEST-001",
                            new BigDecimal("1500.00"),
                            "ZAR",
                            "ZA",
                            TransactionChannel.CARD,
                            Instant.parse("2026-11-13T10:15:30.123456Z")
                    )
            );

            int nextVersion = ruleSetVersionRepository.findAll()
                    .stream()
                    .mapToInt(RuleSetVersion::getVersionNumber)
                    .max()
                    .orElse(0) + 1;

            RuleSetVersion ruleSet =
                    ruleSetVersionRepository.saveAndFlush(
                            new RuleSetVersion(
                                    nextVersion,
                                    "Risk evaluation concurrency test",
                                    "TEST"
                            )
                    );

            ObjectNode condition =
                    JsonNodeFactory.instance.objectNode();

            condition.put("field", "amount");
            condition.put("operator", "GT");
            condition.put("value", 1000);

            riskRuleRepository.saveAndFlush(
                    new RiskRule(
                            ruleSet,
                            "TEST_CONCURRENCY_AMOUNT_RULE",
                            "Concurrency test amount rule",
                            "Concurrency integration test rule.",
                            condition,
                            45,
                            true
                    )
            );

            ruleSet.publish();
            ruleSetVersionRepository.saveAndFlush(ruleSet);

            RiskEngineConfiguration configuration =
                    riskEngineConfigurationRepository
                            .findById(RiskEngineConfiguration.CONFIGURATION_ID)
                            .orElseThrow();
            UUID previousActiveVersionId =
                    configuration.getActiveRuleSetVersion() == null
                            ? null
                            : configuration.getActiveRuleSetVersion()
                                    .getRuleSetVersionId();

            configuration.activate(ruleSet);
            riskEngineConfigurationRepository.saveAndFlush(configuration);

            return new Fixture(
                    customer.getCustomerId(),
                    transaction.getTransactionId(),
                    ruleSet.getRuleSetVersionId(),
                    previousActiveVersionId
            );
        });

        if (fixture == null) {
            throw new IllegalStateException(
                    "Could not create concurrency test fixtures."
            );
        }

        return fixture;
    }

    private void deleteFixture(
            TransactionTemplate transactionTemplate,
            Fixture fixture) {

        transactionTemplate.executeWithoutResult(status -> {

            List<RiskDecision> decisions =
                    riskDecisionRepository
                            .findByTransaction_TransactionIdOrderByDecisionSequenceDesc(
                                    fixture.transactionId()
                            );

            for (RiskDecision decision : decisions) {

                List<RiskRuleMatch> matches =
                        riskRuleMatchRepository
                                .findByRiskDecisionOrderByCreatedAtAsc(
                                        decision
                                );

                riskRuleMatchRepository.deleteAll(matches);
            }

            riskRuleMatchRepository.flush();

            // Remove investigation audit children and cases before their parent decisions.
            for (RiskDecision decision : decisions) {
                investigationCaseRepository
                        .findByRiskDecision_RiskDecisionId(
                                decision.getRiskDecisionId()
                        )
                        .ifPresent(investigationCase -> {
                            var events = investigationCaseEventRepository
                                    .findByInvestigationCase_InvestigationCaseIdOrderByCreatedAtAsc(
                                            investigationCase.getInvestigationCaseId()
                                    );

                            investigationCaseEventRepository.deleteAll(events);
                            investigationCaseEventRepository.flush();

                            investigationCaseRepository.delete(investigationCase);
                            investigationCaseRepository.flush();
                        });
            }

            riskDecisionRepository.deleteAll(decisions);
            riskDecisionRepository.flush();

            transactionRepository.deleteById(fixture.transactionId());
            transactionRepository.flush();

            RiskEngineConfiguration configuration =
                    riskEngineConfigurationRepository
                            .findById(RiskEngineConfiguration.CONFIGURATION_ID)
                            .orElseThrow();

            if (fixture.previousActiveVersionId() == null) {
                configuration.clearActiveRuleSet();
            } else {
                RuleSetVersion previousActiveVersion =
                        ruleSetVersionRepository
                                .findById(fixture.previousActiveVersionId())
                                .orElseThrow();
                configuration.activate(previousActiveVersion);
            }
            riskEngineConfigurationRepository.saveAndFlush(configuration);

            RuleSetVersion ruleSet = ruleSetVersionRepository
                    .findById(fixture.ruleSetVersionId())
                    .orElseThrow();

            List<RiskRule> rules = riskRuleRepository
                    .findByRuleSetVersionAndEnabledTrueOrderByRuleCodeAsc(
                            ruleSet
                    );

            riskRuleRepository.deleteAll(rules);
            riskRuleRepository.flush();

            ruleSetVersionRepository.delete(ruleSet);
            ruleSetVersionRepository.flush();

            customerRepository.deleteById(fixture.customerId());
            customerRepository.flush();
        });
    }

    private record Fixture(
            UUID customerId,
            UUID transactionId,
            UUID ruleSetVersionId,
            UUID previousActiveVersionId) {
    }

    private record AttemptResult(
            RiskEvaluationReceipt receipt,
            boolean alreadyEvaluated) {
    }
}
