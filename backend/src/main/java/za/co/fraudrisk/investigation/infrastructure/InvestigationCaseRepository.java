package za.co.fraudrisk.investigation.infrastructure;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import za.co.fraudrisk.investigation.domain.InvestigationCase;
import za.co.fraudrisk.investigation.domain.InvestigationCaseStatus;

public interface InvestigationCaseRepository
        extends JpaRepository<InvestigationCase, UUID> {

    boolean existsByRiskDecision_RiskDecisionId(UUID riskDecisionId);

    Optional<InvestigationCase> findByRiskDecision_RiskDecisionId(
            UUID riskDecisionId);

    Page<InvestigationCase> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<InvestigationCase> findByStatusOrderByCreatedAtDesc(
            InvestigationCaseStatus status,
            Pageable pageable);

    long countByStatus(InvestigationCaseStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT investigationCase
            FROM InvestigationCase investigationCase
            WHERE investigationCase.investigationCaseId = :caseId
            """)
    Optional<InvestigationCase> findByIdForUpdate(
            @Param("caseId") UUID caseId);
}
