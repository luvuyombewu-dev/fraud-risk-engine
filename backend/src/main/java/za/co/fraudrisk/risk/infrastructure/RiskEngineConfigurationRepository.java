package za.co.fraudrisk.risk.infrastructure;

import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import za.co.fraudrisk.risk.domain.RiskEngineConfiguration;

public interface RiskEngineConfigurationRepository
        extends JpaRepository<RiskEngineConfiguration, Short> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT configuration
            FROM RiskEngineConfiguration configuration
            WHERE configuration.configurationId = :configurationId
            """)
    Optional<RiskEngineConfiguration> findByIdForUpdate(
            @Param("configurationId") short configurationId
    );
}
