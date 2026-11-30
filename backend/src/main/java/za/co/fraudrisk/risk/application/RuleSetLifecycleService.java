package za.co.fraudrisk.risk.application;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import za.co.fraudrisk.risk.api.RuleSetValidationIssue;
import za.co.fraudrisk.risk.api.RuleSetValidationResponse;
import za.co.fraudrisk.risk.api.RuleSetVersionResponse;
import za.co.fraudrisk.risk.domain.RiskEngineConfiguration;
import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.risk.domain.RuleSetStatus;
import za.co.fraudrisk.risk.domain.RuleSetVersion;
import za.co.fraudrisk.risk.infrastructure.RiskEngineConfigurationRepository;
import za.co.fraudrisk.risk.infrastructure.RiskRuleRepository;
import za.co.fraudrisk.risk.infrastructure.RuleSetVersionRepository;

@Service
public class RuleSetLifecycleService {

    private final RuleSetVersionRepository ruleSetVersionRepository;
    private final RiskRuleRepository riskRuleRepository;
    private final RiskEngineConfigurationRepository configurationRepository;
    private final RiskRuleEvaluator riskRuleEvaluator;
    private final RiskScoringPolicy riskScoringPolicy;

    public RuleSetLifecycleService(
            RuleSetVersionRepository ruleSetVersionRepository,
            RiskRuleRepository riskRuleRepository,
            RiskEngineConfigurationRepository configurationRepository,
            RiskRuleEvaluator riskRuleEvaluator,
            RiskScoringPolicy riskScoringPolicy) {

        this.ruleSetVersionRepository = ruleSetVersionRepository;
        this.riskRuleRepository = riskRuleRepository;
        this.configurationRepository = configurationRepository;
        this.riskRuleEvaluator = riskRuleEvaluator;
        this.riskScoringPolicy = riskScoringPolicy;
    }

    @Transactional(readOnly = true)
    public RuleSetValidationResponse validate(UUID ruleSetVersionId) {

        RuleSetVersion ruleSet = findRuleSetVersion(ruleSetVersionId);
        ensureNotRetired(ruleSet);

        return validateRules(ruleSet);
    }

    @Transactional
    public RuleSetVersionResponse publish(UUID ruleSetVersionId) {

        RuleSetVersion ruleSet =
                findRuleSetVersionForUpdate(ruleSetVersionId);

        ensureDraft(ruleSet);

        RuleSetValidationResponse validation = validateRules(ruleSet);

        if (!validation.valid()) {
            throw new RuleSetValidationFailedException(validation);
        }

        ruleSet.publish();

        return RuleSetVersionResponse.from(
                ruleSetVersionRepository.saveAndFlush(ruleSet)
        );
    }

    @Transactional
    public RuleSetVersionResponse activate(UUID ruleSetVersionId) {

        RiskEngineConfiguration configuration =
                findConfigurationForUpdate();

        RuleSetVersion ruleSet =
                findRuleSetVersionForUpdate(ruleSetVersionId);

        ensurePublished(ruleSet);
        ensureValidForActivation(ruleSet);

        configuration.activate(ruleSet);
        configurationRepository.saveAndFlush(configuration);

        return RuleSetVersionResponse.from(ruleSet);
    }

    @Transactional
    public RuleSetVersionResponse rollback(UUID targetVersionId) {

        RiskEngineConfiguration configuration =
                findConfigurationForUpdate();

        RuleSetVersion target =
                findRuleSetVersionForUpdate(targetVersionId);

        ensurePublished(target);

        RuleSetVersion active = configuration.getActiveRuleSetVersion();

        if (active == null) {
            throw new IllegalStateException(
                    "Rollback is unavailable because no rule-set version is currently active."
            );
        }

        if (target.getVersionNumber() >= active.getVersionNumber()) {
            throw new IllegalStateException(
                    "Rollback target must be older than the currently active rule-set version."
            );
        }

        ensureValidForActivation(target);

        configuration.activate(target);
        configurationRepository.saveAndFlush(configuration);

        return RuleSetVersionResponse.from(target);
    }

    @Transactional
    public RuleSetVersionResponse retire(UUID ruleSetVersionId) {

        RiskEngineConfiguration configuration =
                findConfigurationForUpdate();

        RuleSetVersion ruleSet =
                findRuleSetVersionForUpdate(ruleSetVersionId);

        ensurePublished(ruleSet);

        RuleSetVersion active = configuration.getActiveRuleSetVersion();

        if (active != null
                && active.getRuleSetVersionId().equals(
                        ruleSet.getRuleSetVersionId())) {

            throw new IllegalStateException(
                    "The active rule-set version cannot be retired. Activate another version first."
            );
        }

        ruleSet.retire();

        return RuleSetVersionResponse.from(
                ruleSetVersionRepository.saveAndFlush(ruleSet)
        );
    }

    @Transactional(readOnly = true)
    public RuleSetVersionResponse getActiveVersion() {

        RuleSetVersion active = configurationRepository
                .findById(RiskEngineConfiguration.CONFIGURATION_ID)
                .map(RiskEngineConfiguration::getActiveRuleSetVersion)
                .orElse(null);

        if (active == null || active.getStatus() != RuleSetStatus.PUBLISHED) {
            throw new NoActiveRuleSetException();
        }

        return RuleSetVersionResponse.from(active);
    }

    private RuleSetValidationResponse validateRules(
            RuleSetVersion ruleSet) {

        List<RiskRule> rules =
                riskRuleRepository.findByRuleSetVersionOrderByRuleCodeAsc(
                        ruleSet
                );

        int enabledRules = (int) rules.stream()
                .filter(RiskRule::isEnabled)
                .count();

        List<RuleSetValidationIssue> issues = new ArrayList<>();

        if (rules.isEmpty()) {
            issues.add(new RuleSetValidationIssue(
                    null,
                    "NO_RULES",
                    "At least one risk rule must be configured."
            ));
        } else if (enabledRules == 0) {
            issues.add(new RuleSetValidationIssue(
                    null,
                    "NO_ENABLED_RULES",
                    "At least one risk rule must be enabled."
            ));
        }

        for (RiskRule rule : rules) {
            try {
                riskRuleEvaluator.validateCondition(
                        rule.getConditionConfig(),
                        rule.getRuleCode()
                );
            } catch (InvalidRiskRuleException exception) {
                issues.add(new RuleSetValidationIssue(
                        rule.getRuleCode(),
                        "INVALID_CONDITION",
                        exception.getMessage()
                ));
            }
        }

        return new RuleSetValidationResponse(
                ruleSet.getRuleSetVersionId(),
                ruleSet.getVersionNumber(),
                ruleSet.getStatus(),
                issues.isEmpty(),
                rules.size(),
                enabledRules,
                riskScoringPolicy.getReviewThreshold(),
                riskScoringPolicy.getBlockThreshold(),
                Instant.now().truncatedTo(ChronoUnit.MICROS),
                List.copyOf(issues)
        );
    }

    private void ensureValidForActivation(RuleSetVersion ruleSet) {

        RuleSetValidationResponse validation = validateRules(ruleSet);

        if (!validation.valid()) {
            throw new RuleSetValidationFailedException(validation);
        }
    }

    private void ensureDraft(RuleSetVersion ruleSet) {

        if (ruleSet.getStatus() != RuleSetStatus.DRAFT) {
            throw new IllegalStateException(
                    "Only draft rule-set versions can be published."
            );
        }
    }

    private void ensurePublished(RuleSetVersion ruleSet) {

        if (ruleSet.getStatus() != RuleSetStatus.PUBLISHED) {
            throw new IllegalStateException(
                    "Only published rule-set versions can be activated, rolled back or retired."
            );
        }
    }

    private void ensureNotRetired(RuleSetVersion ruleSet) {

        if (ruleSet.getStatus() == RuleSetStatus.RETIRED) {
            throw new IllegalStateException(
                    "Retired rule-set versions cannot be validated."
            );
        }
    }

    private RuleSetVersion findRuleSetVersion(UUID ruleSetVersionId) {

        return ruleSetVersionRepository.findById(ruleSetVersionId)
                .orElseThrow(
                        () -> new RuleSetVersionNotFoundException(
                                ruleSetVersionId
                        )
                );
    }

    private RuleSetVersion findRuleSetVersionForUpdate(
            UUID ruleSetVersionId) {

        return ruleSetVersionRepository.findByIdForUpdate(ruleSetVersionId)
                .orElseThrow(
                        () -> new RuleSetVersionNotFoundException(
                                ruleSetVersionId
                        )
                );
    }

    private RiskEngineConfiguration findConfigurationForUpdate() {

        return configurationRepository
                .findByIdForUpdate(RiskEngineConfiguration.CONFIGURATION_ID)
                .orElseThrow(() -> new IllegalStateException(
                        "Risk engine configuration is missing. Apply the latest database migrations."
                ));
    }
}
