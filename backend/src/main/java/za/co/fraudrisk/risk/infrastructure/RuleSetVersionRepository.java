package za.co.fraudrisk.risk.infrastructure;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import za.co.fraudrisk.risk.domain.RuleSetStatus;
import za.co.fraudrisk.risk.domain.RuleSetVersion;

public interface RuleSetVersionRepository
        extends JpaRepository<RuleSetVersion, UUID> {

    Optional<RuleSetVersion> findByVersionNumber(int versionNumber);

    Optional<RuleSetVersion> findFirstByStatusOrderByVersionNumberDesc(
            RuleSetStatus status);

    @Query(
            value = "SELECT nextval('rule_set_version_number_seq')",
            nativeQuery = true
    )
    Long nextVersionNumber();
}
