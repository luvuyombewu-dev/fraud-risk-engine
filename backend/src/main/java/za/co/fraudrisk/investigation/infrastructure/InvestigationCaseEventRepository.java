package za.co.fraudrisk.investigation.infrastructure;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import za.co.fraudrisk.investigation.domain.InvestigationCaseEvent;

public interface InvestigationCaseEventRepository
        extends JpaRepository<InvestigationCaseEvent, UUID> {

    List<InvestigationCaseEvent>
            findByInvestigationCase_InvestigationCaseIdOrderByCreatedAtAsc(
                    UUID investigationCaseId);
}
