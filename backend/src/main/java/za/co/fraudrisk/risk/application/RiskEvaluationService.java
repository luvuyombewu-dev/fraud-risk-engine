package za.co.fraudrisk.risk.application;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import za.co.fraudrisk.investigation.application.InvestigationCaseService;
import za.co.fraudrisk.risk.domain.RiskDecision;
import za.co.fraudrisk.risk.domain.RiskEngineConfiguration;
import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.risk.domain.RiskRuleMatch;
import za.co.fraudrisk.risk.domain.RuleSetStatus;
import za.co.fraudrisk.risk.domain.RuleSetVersion;
import za.co.fraudrisk.risk.infrastructure.RiskDecisionRepository;
import za.co.fraudrisk.risk.infrastructure.RiskEngineConfigurationRepository;
import za.co.fraudrisk.risk.infrastructure.RiskRuleMatchRepository;
import za.co.fraudrisk.risk.infrastructure.RiskRuleRepository;
import za.co.fraudrisk.transaction.application.TransactionNotFoundException;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionStatus;
import za.co.fraudrisk.transaction.infrastructure.TransactionRepository;
import za.co.fraudrisk.velocity.VelocityEvaluationContext;
import za.co.fraudrisk.velocity.VelocityRiskService;

@Service
public class RiskEvaluationService {

    private static final String SCORING_METHOD = "SUM_CAPPED_AT_100";

    private final TransactionRepository transactionRepository;
    private final RiskEngineConfigurationRepository riskEngineConfigurationRepository;
    private final RiskRuleRepository riskRuleRepository;
    private final RiskDecisionRepository riskDecisionRepository;
    private final RiskRuleMatchRepository riskRuleMatchRepository;
    private final RiskRuleEvaluator riskRuleEvaluator;
    private final RiskScoringPolicy riskScoringPolicy;
    private final VelocityRiskService velocityRiskService;
    private final InvestigationCaseService investigationCaseService;

    public RiskEvaluationService(
            TransactionRepository transactionRepository,
            RiskEngineConfigurationRepository riskEngineConfigurationRepository,
            RiskRuleRepository riskRuleRepository,
            RiskDecisionRepository riskDecisionRepository,
            RiskRuleMatchRepository riskRuleMatchRepository,
            RiskRuleEvaluator riskRuleEvaluator,
            RiskScoringPolicy riskScoringPolicy,
            VelocityRiskService velocityRiskService,
            InvestigationCaseService investigationCaseService) {

        this.transactionRepository = transactionRepository;
        this.riskEngineConfigurationRepository = riskEngineConfigurationRepository;
        this.riskRuleRepository = riskRuleRepository;
        this.riskDecisionRepository = riskDecisionRepository;
        this.riskRuleMatchRepository = riskRuleMatchRepository;
        this.riskRuleEvaluator = riskRuleEvaluator;
        this.riskScoringPolicy = riskScoringPolicy;
        this.velocityRiskService = velocityRiskService;
        this.investigationCaseService = investigationCaseService;
    }

    @Transactional
    public RiskEvaluationReceipt evaluate(UUID transactionId) {

        Transaction transaction = transactionRepository
                .findByIdForUpdate(transactionId)
                .orElseThrow(() ->
                        new TransactionNotFoundException(transactionId));

        if (transaction.getStatus() != TransactionStatus.RECEIVED) {
            throw new TransactionAlreadyEvaluatedException(
                    transactionId,
                    transaction.getStatus()
            );
        }

        RuleSetVersion ruleSet = riskEngineConfigurationRepository
                .findById(RiskEngineConfiguration.CONFIGURATION_ID)
                .map(RiskEngineConfiguration::getActiveRuleSetVersion)
                .filter(activeVersion ->
                        activeVersion.getStatus() == RuleSetStatus.PUBLISHED)
                .orElseThrow(NoPublishedRuleSetException::new);

        List<RiskRule> rules = riskRuleRepository
                .findByRuleSetVersionAndEnabledTrueOrderByRuleCodeAsc(ruleSet);

        if (rules.isEmpty()) {
            throw new NoEnabledRiskRulesException(ruleSet.getVersionNumber());
        }

        // Validate first so malformed velocity configuration never reaches Redis.
        rules.forEach(rule -> riskRuleEvaluator.validateCondition(
                rule.getConditionConfig(),
                rule.getRuleCode()
        ));

        VelocityEvaluationContext velocityContext =
                velocityRiskService.evaluate(transaction, rules);

        RiskEvaluationResult evaluation = riskRuleEvaluator.evaluate(
                transaction,
                rules,
                velocityContext
        );

        int decisionSequence = nextDecisionSequence(transactionId);
        ObjectNode explanation = createDecisionExplanation(ruleSet, evaluation);

        RiskDecision decision = new RiskDecision(
                transaction,
                decisionSequence,
                ruleSet,
                evaluation.riskScore(),
                evaluation.outcome(),
                explanation
        );
        riskDecisionRepository.saveAndFlush(decision);

        List<RiskRuleMatch> matches = evaluation.matchedRules()
                .stream()
                .map(match -> new RiskRuleMatch(
                        decision,
                        match.rule(),
                        match.pointsAwarded(),
                        match.explanation()
                ))
                .toList();

        riskRuleMatchRepository.saveAll(matches);
        riskRuleMatchRepository.flush();

        transaction.markEvaluated();
        transactionRepository.saveAndFlush(transaction);

        // Case creation participates in this transaction. A failure to persist
        // the case therefore also rolls back the live risk decision.
        investigationCaseService.openAutomatically(decision);

        List<MatchedRuleReceipt> matchedRuleReceipts = evaluation.matchedRules()
                .stream()
                .map(match -> new MatchedRuleReceipt(
                        match.rule().getRuleCode(),
                        match.pointsAwarded(),
                        match.explanation()
                ))
                .toList();

        return new RiskEvaluationReceipt(
                decision.getRiskDecisionId(),
                transaction.getTransactionId(),
                decision.getDecisionSequence(),
                ruleSet.getRuleSetVersionId(),
                ruleSet.getVersionNumber(),
                decision.getRiskScore(),
                decision.getOutcome(),
                decision.getEvaluatedAt(),
                matchedRuleReceipts
        );
    }

    private int nextDecisionSequence(UUID transactionId) {
        int previousSequence = riskDecisionRepository
                .findFirstByTransaction_TransactionIdOrderByDecisionSequenceDesc(
                        transactionId)
                .map(RiskDecision::getDecisionSequence)
                .orElse(0);

        return Math.addExact(previousSequence, 1);
    }

    private ObjectNode createDecisionExplanation(
            RuleSetVersion ruleSet,
            RiskEvaluationResult evaluation) {

        ObjectNode explanation = JsonNodeFactory.instance.objectNode();
        explanation.put(
                "summary",
                evaluation.matchedRules().isEmpty()
                        ? "No configured risk rules matched the transaction."
                        : evaluation.matchedRules().size()
                                + " risk rule(s) matched the transaction."
        );
        explanation.put("ruleSetVersion", ruleSet.getVersionNumber());
        explanation.put("scoringMethod", SCORING_METHOD);
        explanation.put("riskScore", evaluation.riskScore());
        explanation.put("outcome", evaluation.outcome().name());
        explanation.put("reviewThreshold", riskScoringPolicy.getReviewThreshold());
        explanation.put("blockThreshold", riskScoringPolicy.getBlockThreshold());
        explanation.put("matchedRuleCount", evaluation.matchedRules().size());
        var matchedRuleCodes = explanation.putArray("matchedRuleCodes");
        evaluation.matchedRules().forEach(match ->
                matchedRuleCodes.add(match.rule().getRuleCode()));

        return explanation;
    }
}
