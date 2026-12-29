package za.co.fraudrisk.replay.infrastructure;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import za.co.fraudrisk.replay.domain.ReplayResult;

public interface ReplayResultRepository extends JpaRepository<ReplayResult, UUID> {

    Page<ReplayResult> findByReplayRunIdOrderByEvaluatedAtAsc(UUID replayRunId,
            Pageable pageable);

    long countByReplayRunId(UUID replayRunId);
}
