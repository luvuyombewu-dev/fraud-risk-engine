package za.co.fraudrisk.replay.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import za.co.fraudrisk.replay.api.CreateReplayRequest;
import za.co.fraudrisk.replay.api.ReplayResultResponse;
import za.co.fraudrisk.replay.api.ReplayRunResponse;
import za.co.fraudrisk.replay.domain.ReplayResult;
import za.co.fraudrisk.replay.domain.ReplayRun;
import za.co.fraudrisk.replay.infrastructure.ReplayResultRepository;
import za.co.fraudrisk.replay.infrastructure.ReplayRunRepository;
import za.co.fraudrisk.risk.application.RiskEvaluationResult;
import za.co.fraudrisk.risk.application.RiskRuleEvaluator;
import za.co.fraudrisk.risk.domain.RiskDecision;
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

@Service
public class ReplayService {

    private static final int PAGE_SIZE = 100;
    private static final int MAX_TRANSACTIONS_PER_RUN = 5_000;

    private final ReplayRunRepository replayRunRepository;
    private final ReplayResultRepository replayResultRepository;
    private final RuleSetVersionRepository ruleSetVersionRepository;
    private final RiskRuleRepository riskRuleRepository;
    private final TransactionRepository transactionRepository;
    private final RiskDecisionRepository riskDecisionRepository;
    private final RiskRuleEvaluator riskRuleEvaluator;
    private final VelocityRiskService velocityRiskService;

    public ReplayService(
            ReplayRunRepository replayRunRepository,
            ReplayResultRepository replayResultRepository,
            RuleSetVersionRepository ruleSetVersionRepository,
            RiskRuleRepository riskRuleRepository,
            TransactionRepository transactionRepository,
            RiskDecisionRepository riskDecisionRepository,
            RiskRuleEvaluator riskRuleEvaluator,
            VelocityRiskService velocityRiskService) {
        this.replayRunRepository = replayRunRepository;
        this.replayResultRepository = replayResultRepository;
        this.ruleSetVersionRepository = ruleSetVersionRepository;
        this.riskRuleRepository = riskRuleRepository;
        this.transactionRepository = transactionRepository;
        this.riskDecisionRepository = riskDecisionRepository;
        this.riskRuleEvaluator = riskRuleEvaluator;
        this.velocityRiskService = velocityRiskService;
    }

    /**
     * Re-evaluates already evaluated transactions against one immutable published
     * rule-set version. Original transactions and live risk decisions are read only.
     */
    @Transactional
    public ReplayRunResponse run(CreateReplayRequest request) {
        validateRequest(request);

        RuleSetVersion ruleSet = ruleSetVersionRepository.findById(request.ruleSetVersionId())
                .orElseThrow(() -> new ReplayResourceNotFoundException(
                        "Rule-set version", request.ruleSetVersionId()));
        if (ruleSet.getStatus() != RuleSetStatus.PUBLISHED) {
            throw new ReplayRequestValidationException(
                    "Replay requires a published rule-set version.");
        }

        List<RiskRule> rules = riskRuleRepository
                .findByRuleSetVersionAndEnabledTrueOrderByRuleCodeAsc(ruleSet);
        if (rules.isEmpty()) {
            throw new ReplayRequestValidationException(
                    "The selected rule-set version has no enabled risk rules.");
        }
        rules.forEach(rule -> riskRuleEvaluator.validateCondition(
                rule.getConditionConfig(), rule.getRuleCode()));

        long matchingTransactions = transactionRepository.countByStatusAndOccurredAtBetween(
                TransactionStatus.EVALUATED,
                request.fromOccurredAt(),
                request.throughOccurredAt());
        if (matchingTransactions > MAX_TRANSACTIONS_PER_RUN) {
            throw new ReplayRequestValidationException(
                    "The selected range contains " + matchingTransactions
                            + " evaluated transactions; the maximum per replay is "
                            + MAX_TRANSACTIONS_PER_RUN + ". Narrow the date range.");
        }

        ReplayRun run = replayRunRepository.saveAndFlush(new ReplayRun(
                ruleSet.getRuleSetVersionId(),
                request.fromOccurredAt(),
                request.throughOccurredAt(),
                Instant.now()));

        int scanned = 0;
        int passCount = 0;
        int reviewCount = 0;
        int blockCount = 0;
        int pageNumber = 0;
        Page<Transaction> transactionPage;

        do {
            transactionPage = transactionRepository
                    .findByStatusAndOccurredAtBetweenOrderByOccurredAtAscTransactionIdAsc(
                            TransactionStatus.EVALUATED,
                            request.fromOccurredAt(),
                            request.throughOccurredAt(),
                            PageRequest.of(pageNumber, PAGE_SIZE));

            List<Transaction> transactions = transactionPage.getContent();
            if (!transactions.isEmpty()) {
                List<UUID> transactionIds = transactions.stream()
                        .map(Transaction::getTransactionId)
                        .toList();

                Map<UUID, RiskDecision> originalDecisions = latestOriginalDecisions(
                        riskDecisionRepository.findAllByTransactionIds(transactionIds));
                List<ReplayResult> results = new ArrayList<>(transactions.size());

                for (Transaction transaction : transactions) {
                    VelocityEvaluationContext velocityContext =
                            velocityRiskService.evaluateForReplay(transaction, rules);
                    RiskEvaluationResult evaluation = riskRuleEvaluator.evaluate(
                            transaction, rules, velocityContext);

                    results.add(new ReplayResult(
                            run.getReplayRunId(),
                            transaction.getTransactionId(),
                            originalDecisions.get(transaction.getTransactionId()),
                            evaluation.riskScore(),
                            evaluation.outcome(),
                            matchedRulesJson(evaluation),
                            Instant.now()));

                    switch (evaluation.outcome()) {
                        case PASS -> passCount++;
                        case REVIEW -> reviewCount++;
                        case BLOCK -> blockCount++;
                    }
                }

                replayResultRepository.saveAll(results);
                scanned += transactions.size();
            }
            pageNumber++;
        } while (transactionPage.hasNext());

        run.complete(scanned, passCount, reviewCount, blockCount, Instant.now());
        replayRunRepository.saveAndFlush(run);
        return ReplayRunResponse.from(run);
    }

    @Transactional(readOnly = true)
    public ReplayRunResponse getRun(UUID replayRunId) {
        return ReplayRunResponse.from(findRun(replayRunId));
    }

    @Transactional(readOnly = true)
    public Page<ReplayRunResponse> listRuns(Pageable pageable) {
        return replayRunRepository.findAllByOrderByCreatedAtDesc(pageable)
                .map(ReplayRunResponse::from);
    }

    @Transactional(readOnly = true)
    public Page<ReplayResultResponse> getResults(UUID replayRunId, Pageable pageable) {
        findRun(replayRunId);
        return replayResultRepository.findByReplayRunIdOrderByEvaluatedAtAsc(
                replayRunId, pageable).map(ReplayResultResponse::from);
    }

    private void validateRequest(CreateReplayRequest request) {
        if (request == null
                || request.ruleSetVersionId() == null
                || request.fromOccurredAt() == null
                || request.throughOccurredAt() == null) {
            throw new ReplayRequestValidationException(
                    "Rule-set version, from time and through time are required.");
        }
        if (request.fromOccurredAt().isAfter(request.throughOccurredAt())) {
            throw new ReplayRequestValidationException(
                    "fromOccurredAt must be before or equal to throughOccurredAt.");
        }
    }

    private ReplayRun findRun(UUID replayRunId) {
        return replayRunRepository.findById(replayRunId)
                .orElseThrow(() -> new ReplayResourceNotFoundException(
                        "Replay run", replayRunId));
    }

    private Map<UUID, RiskDecision> latestOriginalDecisions(List<RiskDecision> decisions) {
        Map<UUID, RiskDecision> latest = new HashMap<>();
        for (RiskDecision decision : decisions) {
            latest.putIfAbsent(
                    decision.getTransaction().getTransactionId(), decision);
        }
        return latest;
    }

    private ArrayNode matchedRulesJson(RiskEvaluationResult evaluation) {
        ArrayNode matches = JsonNodeFactory.instance.arrayNode();
        evaluation.matchedRules().forEach(match -> {
            ObjectNode item = JsonNodeFactory.instance.objectNode();
            item.put("ruleCode", match.rule().getRuleCode());
            item.put("pointsAwarded", match.pointsAwarded());
            item.put("explanation", match.explanation());
            matches.add(item);
        });
        return matches;
    }
}
