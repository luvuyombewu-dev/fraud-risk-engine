package za.co.fraudrisk.risk.application;

import java.util.List;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import za.co.fraudrisk.risk.api.CreateRiskRuleRequest;
import za.co.fraudrisk.risk.api.RiskRuleResponse;
import za.co.fraudrisk.risk.api.UpdateRiskRuleEnabledRequest;
import za.co.fraudrisk.risk.api.UpdateRiskRuleRequest;
import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.risk.domain.RuleSetStatus;
import za.co.fraudrisk.risk.domain.RuleSetVersion;
import za.co.fraudrisk.risk.infrastructure.RiskRuleRepository;
import za.co.fraudrisk.risk.infrastructure.RuleSetVersionRepository;

@Service
public class RiskRuleAdminService {

    private static final String RULE_CODE_CONSTRAINT =
            "uq_risk_rule_version_code";

    private final RiskRuleRepository riskRuleRepository;
    private final RuleSetVersionRepository ruleSetVersionRepository;
    private final RiskRuleEvaluator riskRuleEvaluator;

    public RiskRuleAdminService(
            RiskRuleRepository riskRuleRepository,
            RuleSetVersionRepository ruleSetVersionRepository,
            RiskRuleEvaluator riskRuleEvaluator) {

        this.riskRuleRepository = riskRuleRepository;
        this.ruleSetVersionRepository = ruleSetVersionRepository;
        this.riskRuleEvaluator = riskRuleEvaluator;
    }

    @Transactional
    public RiskRuleResponse createRule(
            UUID ruleSetVersionId,
            CreateRiskRuleRequest request) {

        RuleSetVersion ruleSetVersion =
                findRuleSetVersionForUpdate(ruleSetVersionId);

        ensureDraft(ruleSetVersion);

        validateCondition(
                request.conditionConfig(),
                request.ruleCode()
        );

        if (riskRuleRepository.existsByRuleSetVersionAndRuleCode(
                ruleSetVersion,
                request.ruleCode())) {

            throw new DuplicateRiskRuleCodeException(request.ruleCode());
        }

        boolean enabled = request.enabled() == null || request.enabled();

        RiskRule rule = new RiskRule(
                ruleSetVersion,
                request.ruleCode(),
                request.name(),
                request.description(),
                request.conditionConfig(),
                request.score(),
                enabled
        );

        RiskRule savedRule = saveNewRule(rule);

        return RiskRuleResponse.from(savedRule);
    }

    @Transactional(readOnly = true)
    public List<RiskRuleResponse> listRules(UUID ruleSetVersionId) {

        RuleSetVersion ruleSetVersion =
                findRuleSetVersion(ruleSetVersionId);

        return riskRuleRepository
                .findByRuleSetVersionOrderByRuleCodeAsc(ruleSetVersion)
                .stream()
                .map(RiskRuleResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public RiskRuleResponse getRule(
            UUID ruleSetVersionId,
            UUID riskRuleId) {

        RuleSetVersion ruleSetVersion =
                findRuleSetVersion(ruleSetVersionId);

        return RiskRuleResponse.from(
                findRule(ruleSetVersion, ruleSetVersionId, riskRuleId)
        );
    }

    @Transactional
    public RiskRuleResponse updateRule(
            UUID ruleSetVersionId,
            UUID riskRuleId,
            UpdateRiskRuleRequest request) {

        RuleSetVersion ruleSetVersion =
                findRuleSetVersionForUpdate(ruleSetVersionId);

        ensureDraft(ruleSetVersion);

        RiskRule rule = findRule(
                ruleSetVersion,
                ruleSetVersionId,
                riskRuleId
        );

        validateCondition(
                request.conditionConfig(),
                rule.getRuleCode()
        );

        rule.updateConfiguration(
                request.name(),
                request.description(),
                request.conditionConfig(),
                request.score()
        );

        RiskRule savedRule = riskRuleRepository.saveAndFlush(rule);

        return RiskRuleResponse.from(savedRule);
    }

    @Transactional
    public RiskRuleResponse updateEnabledStatus(
            UUID ruleSetVersionId,
            UUID riskRuleId,
            UpdateRiskRuleEnabledRequest request) {

        RuleSetVersion ruleSetVersion =
                findRuleSetVersionForUpdate(ruleSetVersionId);

        ensureDraft(ruleSetVersion);

        RiskRule rule = findRule(
                ruleSetVersion,
                ruleSetVersionId,
                riskRuleId
        );

        if (request.enabled()) {
            rule.enable();
        } else {
            rule.disable();
        }

        RiskRule savedRule = riskRuleRepository.saveAndFlush(rule);

        return RiskRuleResponse.from(savedRule);
    }

    private RiskRule saveNewRule(RiskRule rule) {

        try {
            return riskRuleRepository.saveAndFlush(rule);

        } catch (DataIntegrityViolationException exception) {

            if (isRuleCodeConstraintViolation(exception)) {
                throw new DuplicateRiskRuleCodeException(
                        rule.getRuleCode()
                );
            }

            throw exception;
        }
    }

    private boolean isRuleCodeConstraintViolation(
            DataIntegrityViolationException exception) {

        Throwable cause = exception;

        while (cause != null) {

            String message = cause.getMessage();

            if (message != null
                    && message.contains(RULE_CODE_CONSTRAINT)) {

                return true;
            }

            cause = cause.getCause();
        }

        return false;
    }

    private void validateCondition(
            tools.jackson.databind.JsonNode conditionConfig,
            String ruleCode) {

        try {
            riskRuleEvaluator.validateCondition(
                    conditionConfig,
                    ruleCode
            );

        } catch (InvalidRiskRuleException exception) {

            throw new IllegalArgumentException(
                    "Invalid condition configuration: "
                            + exception.getMessage(),
                    exception
            );
        }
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

    private RuleSetVersion findRuleSetVersion(UUID ruleSetVersionId) {

        return ruleSetVersionRepository.findById(ruleSetVersionId)
                .orElseThrow(
                        () -> new RuleSetVersionNotFoundException(
                                ruleSetVersionId
                        )
                );
    }

    private RiskRule findRule(
            RuleSetVersion ruleSetVersion,
            UUID ruleSetVersionId,
            UUID riskRuleId) {

        return riskRuleRepository
                .findByRiskRuleIdAndRuleSetVersion_RuleSetVersionId(
                        riskRuleId,
                        ruleSetVersion.getRuleSetVersionId()
                )
                .orElseThrow(
                        () -> new RiskRuleNotFoundException(
                                ruleSetVersionId,
                                riskRuleId
                        )
                );
    }

    private void ensureDraft(RuleSetVersion ruleSetVersion) {

        if (ruleSetVersion.getStatus() != RuleSetStatus.DRAFT) {
            throw new IllegalStateException(
                    "Only draft rule-set versions can be modified."
            );
        }
    }
}