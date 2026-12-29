package za.co.fraudrisk.replay;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import za.co.fraudrisk.replay.api.CreateReplayRequest;
import za.co.fraudrisk.replay.api.ReplayRunResponse;
import za.co.fraudrisk.replay.application.ReplayRequestValidationException;
import za.co.fraudrisk.replay.application.ReplayService;
import za.co.fraudrisk.replay.domain.ReplayRun;
import za.co.fraudrisk.replay.infrastructure.ReplayResultRepository;
import za.co.fraudrisk.replay.infrastructure.ReplayRunRepository;
import za.co.fraudrisk.risk.application.RiskEvaluationResult;
import za.co.fraudrisk.risk.application.RiskRuleEvaluator;
import za.co.fraudrisk.risk.domain.RiskOutcome;
import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.risk.domain.RuleSetStatus;
import za.co.fraudrisk.risk.domain.RuleSetVersion;
import za.co.fraudrisk.risk.infrastructure.RiskDecisionRepository;
import za.co.fraudrisk.risk.infrastructure.RiskRuleRepository;
import za.co.fraudrisk.risk.infrastructure.RuleSetVersionRepository;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionStatus;
import za.co.fraudrisk.transaction.infrastructure.TransactionRepository;
import za.co.fraudrisk.velocity.VelocityEvaluationContext;
import za.co.fraudrisk.velocity.VelocityRiskService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReplayServiceTest {

    private ReplayRunRepository replayRunRepository;
    private ReplayResultRepository replayResultRepository;
    private RuleSetVersionRepository ruleSetVersionRepository;
    private RiskRuleRepository riskRuleRepository;
    private TransactionRepository transactionRepository;
    private RiskDecisionRepository riskDecisionRepository;
    private RiskRuleEvaluator riskRuleEvaluator;
    private VelocityRiskService velocityRiskService;
    private ReplayService replayService;

    @BeforeEach
    void setUp() {
        replayRunRepository = mock(ReplayRunRepository.class);
        replayResultRepository = mock(ReplayResultRepository.class);
        ruleSetVersionRepository = mock(RuleSetVersionRepository.class);
        riskRuleRepository = mock(RiskRuleRepository.class);
        transactionRepository = mock(TransactionRepository.class);
        riskDecisionRepository = mock(RiskDecisionRepository.class);
        riskRuleEvaluator = mock(RiskRuleEvaluator.class);
        velocityRiskService = mock(VelocityRiskService.class);

        replayService = new ReplayService(
                replayRunRepository,
                replayResultRepository,
                ruleSetVersionRepository,
                riskRuleRepository,
                transactionRepository,
                riskDecisionRepository,
                riskRuleEvaluator,
                velocityRiskService);
    }

    @Test
    void rejectsAnInvertedTimeRangeBeforeAccessingRepositories() {
        Instant from = Instant.parse("2026-12-02T12:00:00Z");
        Instant through = Instant.parse("2026-12-01T12:00:00Z");
        CreateReplayRequest request = new CreateReplayRequest(UUID.randomUUID(), from, through);

        assertThrows(ReplayRequestValidationException.class,
                () -> replayService.run(request));

        verify(ruleSetVersionRepository, never()).findById(any());
        verify(transactionRepository, never()).countByStatusAndOccurredAtBetween(
                any(), any(), any());
    }

    @Test
    void replaysEvaluatedTransactionsWithoutWritingLiveRiskDecisionsOrTransactions() {
        UUID ruleSetId = UUID.randomUUID();
        UUID transactionId = UUID.randomUUID();
        Instant from = Instant.parse("2026-12-01T00:00:00Z");
        Instant through = Instant.parse("2026-12-02T00:00:00Z");

        RuleSetVersion ruleSet = mock(RuleSetVersion.class);
        when(ruleSet.getRuleSetVersionId()).thenReturn(ruleSetId);
        when(ruleSet.getStatus()).thenReturn(RuleSetStatus.PUBLISHED);
        when(ruleSetVersionRepository.findById(ruleSetId)).thenReturn(Optional.of(ruleSet));

        RiskRule rule = mock(RiskRule.class);
        when(riskRuleRepository.findByRuleSetVersionAndEnabledTrueOrderByRuleCodeAsc(ruleSet))
                .thenReturn(List.of(rule));
        when(rule.getConditionConfig()).thenReturn(
                tools.jackson.databind.node.JsonNodeFactory.instance.objectNode()
                        .put("field", "amount").put("operator", "GT").put("value", 1000));
        when(rule.getRuleCode()).thenReturn("REPLAY_TEST_AMOUNT");

        Transaction transaction = mock(Transaction.class);
        when(transaction.getTransactionId()).thenReturn(transactionId);
        when(transactionRepository.countByStatusAndOccurredAtBetween(
                TransactionStatus.EVALUATED, from, through)).thenReturn(1L);
        when(transactionRepository
                .findByStatusAndOccurredAtBetweenOrderByOccurredAtAscTransactionIdAsc(
                        TransactionStatus.EVALUATED, from, through, PageRequest.of(0, 100)))
                .thenReturn(new PageImpl<>(List.of(transaction), PageRequest.of(0, 100), 1));
        when(riskDecisionRepository.findAllByTransactionIds(List.of(transactionId)))
                .thenReturn(List.of());
        VelocityEvaluationContext emptyContext = VelocityEvaluationContext.empty();
        when(velocityRiskService.evaluateForReplay(transaction, List.of(rule)))
                .thenReturn(emptyContext);
        when(riskRuleEvaluator.evaluate(transaction, List.of(rule), emptyContext))
                .thenReturn(new RiskEvaluationResult(0, RiskOutcome.PASS, List.of()));
        when(replayRunRepository.saveAndFlush(any(ReplayRun.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ReplayRunResponse response = replayService.run(
                new CreateReplayRequest(ruleSetId, from, through));

        assertEquals("COMPLETED", response.status());
        assertEquals(1, response.transactionsScanned());
        assertEquals(1, response.passCount());
        assertEquals(0, response.reviewCount());
        assertEquals(0, response.blockCount());
        verify(replayResultRepository).saveAll(any());
        verify(velocityRiskService).evaluateForReplay(transaction, List.of(rule));
        verify(velocityRiskService, never()).evaluate(transaction, List.of(rule));
        verify(riskDecisionRepository, never()).save(any());
        verify(transactionRepository, never()).save(any());
    }
}
