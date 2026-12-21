package za.co.fraudrisk.replay.infrastructure;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import za.co.fraudrisk.replay.domain.ReplayRun;

public interface ReplayRunRepository extends JpaRepository<ReplayRun, UUID> {

    Page<ReplayRun> findAllByOrderByCreatedAtDesc(Pageable pageable);

    long countByStatus(String status);
}
