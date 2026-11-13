package za.co.fraudrisk.risk.infrastructure;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.risk.domain.RuleSetVersion;

public interface RiskRuleRepository
        extends JpaRepository<RiskRule, UUID> {

    List<RiskRule> findByRuleSetVersionAndEnabledTrueOrderByRuleCodeAsc(
            RuleSetVersion ruleSetVersion);

    List<RiskRule> findByRuleSetVersionOrderByRuleCodeAsc(
            RuleSetVersion ruleSetVersion);
}
