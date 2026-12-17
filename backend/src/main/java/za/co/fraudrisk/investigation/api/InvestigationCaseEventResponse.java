package za.co.fraudrisk.investigation.api;

import java.time.Instant;
import java.util.UUID;

import za.co.fraudrisk.investigation.domain.InvestigationCaseEvent;
import za.co.fraudrisk.investigation.domain.InvestigationEventType;

public record InvestigationCaseEventResponse(
        UUID eventId,
        InvestigationEventType eventType,
        String actor,
        String description,
        Instant createdAt
) {

    public static InvestigationCaseEventResponse from(
            InvestigationCaseEvent event) {

        return new InvestigationCaseEventResponse(
                event.getInvestigationCaseEventId(),
                event.getEventType(),
                event.getActor(),
                event.getDescription(),
                event.getCreatedAt()
        );
    }
}
