package za.co.fraudrisk.risk.infrastructure;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import za.co.fraudrisk.risk.domain.RiskDecision;
import za.co.fraudrisk.risk.domain.RiskRuleMatch;

public interface RiskRuleMatchRepository
        extends JpaRepository<RiskRuleMatch, UUID> {

    List<RiskRuleMatch> findByRiskDecisionOrderByCreatedAtAsc(
            RiskDecision riskDecision);
}
