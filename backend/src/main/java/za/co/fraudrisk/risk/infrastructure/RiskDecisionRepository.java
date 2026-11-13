package za.co.fraudrisk.risk.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import za.co.fraudrisk.risk.domain.RiskDecision;

public interface RiskDecisionRepository
        extends JpaRepository<RiskDecision, UUID> {

    Optional<RiskDecision> findFirstByTransaction_TransactionIdOrderByDecisionSequenceDesc(
            UUID transactionId);

    List<RiskDecision> findByTransaction_TransactionIdOrderByDecisionSequenceDesc(
            UUID transactionId);
}
