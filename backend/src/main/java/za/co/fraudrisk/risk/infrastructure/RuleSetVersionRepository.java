package za.co.fraudrisk.risk.infrastructure;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import za.co.fraudrisk.risk.domain.RuleSetStatus;
import za.co.fraudrisk.risk.domain.RuleSetVersion;

public interface RuleSetVersionRepository
        extends JpaRepository<RuleSetVersion, UUID> {

    Optional<RuleSetVersion> findByVersionNumber(int versionNumber);

    Optional<RuleSetVersion> findFirstByStatusOrderByVersionNumberDesc(
            RuleSetStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT ruleSet
            FROM RuleSetVersion ruleSet
            WHERE ruleSet.ruleSetVersionId = :ruleSetVersionId
            """)
    Optional<RuleSetVersion> findByIdForUpdate(
            @Param("ruleSetVersionId") UUID ruleSetVersionId
    );

    @Query(
            value = "SELECT nextval('rule_set_version_number_seq')",
            nativeQuery = true
    )
    Long nextVersionNumber();
}
