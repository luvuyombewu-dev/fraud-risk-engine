package za.co.fraudrisk.risk.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import za.co.fraudrisk.risk.domain.RiskDecision;
import za.co.fraudrisk.risk.domain.RiskOutcome;

public interface RiskDecisionRepository extends JpaRepository<RiskDecision, UUID> {

    Optional<RiskDecision> findFirstByTransaction_TransactionIdOrderByDecisionSequenceDesc(
            UUID transactionId);

    List<RiskDecision> findByTransaction_TransactionIdOrderByDecisionSequenceDesc(
            UUID transactionId);

    long countByOutcome(RiskOutcome outcome);

    @Query("SELECT AVG(decision.riskScore) FROM RiskDecision decision")
    Double findAverageRiskScore();

    @Query("""
            SELECT decision
            FROM RiskDecision decision
            JOIN FETCH decision.transaction transaction
            WHERE transaction.transactionId IN :transactionIds
            ORDER BY transaction.transactionId ASC, decision.decisionSequence DESC
            """)
    List<RiskDecision> findAllByTransactionIds(
            @Param("transactionIds") List<UUID> transactionIds);
}
