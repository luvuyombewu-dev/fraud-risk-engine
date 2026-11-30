package za.co.fraudrisk.risk.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.risk.domain.RuleSetVersion;

public interface RiskRuleRepository extends JpaRepository<RiskRule, UUID> {

    List<RiskRule> findByRuleSetVersionAndEnabledTrueOrderByRuleCodeAsc(
            RuleSetVersion ruleSetVersion);

    List<RiskRule> findByRuleSetVersionOrderByRuleCodeAsc(
            RuleSetVersion ruleSetVersion);

    Optional<RiskRule> findByRiskRuleIdAndRuleSetVersion_RuleSetVersionId(
            UUID riskRuleId,
            UUID ruleSetVersionId);

    boolean existsByRuleSetVersionAndRuleCode(
            RuleSetVersion ruleSetVersion,
            String ruleCode);
}