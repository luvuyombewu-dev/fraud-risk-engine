package za.co.fraudrisk.investigation.application;

import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import za.co.fraudrisk.investigation.api.InvestigationCaseDetailResponse;
import za.co.fraudrisk.investigation.api.InvestigationCaseEventResponse;
import za.co.fraudrisk.investigation.api.InvestigationCaseSummaryResponse;
import za.co.fraudrisk.investigation.api.InvestigationRuleMatchResponse;
import za.co.fraudrisk.investigation.api.InvestigationTransactionSnapshotResponse;
import za.co.fraudrisk.investigation.domain.InvestigationCase;
import za.co.fraudrisk.investigation.domain.InvestigationCaseEvent;
import za.co.fraudrisk.investigation.domain.InvestigationCaseSource;
import za.co.fraudrisk.investigation.domain.InvestigationCaseStatus;
import za.co.fraudrisk.investigation.domain.InvestigationEventType;
import za.co.fraudrisk.investigation.domain.InvestigationResolution;
import za.co.fraudrisk.investigation.infrastructure.InvestigationCaseEventRepository;
import za.co.fraudrisk.investigation.infrastructure.InvestigationCaseRepository;
import za.co.fraudrisk.risk.domain.RiskDecision;
import za.co.fraudrisk.risk.domain.RiskOutcome;
import za.co.fraudrisk.risk.infrastructure.RiskDecisionRepository;
import za.co.fraudrisk.risk.infrastructure.RiskRuleMatchRepository;

@Service
public class InvestigationCaseService {

    private static final String SYSTEM_ACTOR = "SYSTEM";

    private final InvestigationCaseRepository investigationCaseRepository;
    private final InvestigationCaseEventRepository eventRepository;
    private final RiskDecisionRepository riskDecisionRepository;
    private final RiskRuleMatchRepository riskRuleMatchRepository;

    public InvestigationCaseService(
            InvestigationCaseRepository investigationCaseRepository,
            InvestigationCaseEventRepository eventRepository,
            RiskDecisionRepository riskDecisionRepository,
            RiskRuleMatchRepository riskRuleMatchRepository) {

        this.investigationCaseRepository = investigationCaseRepository;
        this.eventRepository = eventRepository;
        this.riskDecisionRepository = riskDecisionRepository;
        this.riskRuleMatchRepository = riskRuleMatchRepository;
    }

    /**
     * Opens a case for every live REVIEW or BLOCK decision. This method joins
     * the risk-evaluation transaction so the decision and its case commit or
     * roll back together.
     */
    @Transactional
    public void openAutomatically(RiskDecision decision) {

        if (decision.getOutcome() == RiskOutcome.PASS) {
            return;
        }

        String description = "Automatically opened because the risk outcome was "
                + decision.getOutcome().name() + ".";

        createCase(
                decision,
                InvestigationCaseSource.AUTOMATIC,
                SYSTEM_ACTOR,
                description
        );
    }

    /** Opens a case manually, including for a PASS decision selected for sampling. */
    @Transactional
    public UUID openManually(UUID riskDecisionId, String actor) {

        RiskDecision decision = riskDecisionRepository.findById(riskDecisionId)
                .orElseThrow(() ->
                        new InvestigationRiskDecisionNotFoundException(riskDecisionId));

        return createCase(
                decision,
                InvestigationCaseSource.MANUAL,
                actor,
                "Manually opened for investigation."
        ).getInvestigationCaseId();
    }

    @Transactional(readOnly = true)
    public Page<InvestigationCaseSummaryResponse> listCases(
            InvestigationCaseStatus status,
            Pageable pageable) {

        Page<InvestigationCase> cases = status == null
                ? investigationCaseRepository.findAllByOrderByCreatedAtDesc(pageable)
                : investigationCaseRepository.findByStatusOrderByCreatedAtDesc(
                        status,
                        pageable
                );

        return cases.map(InvestigationCaseSummaryResponse::from);
    }

    @Transactional(readOnly = true)
    public InvestigationCaseDetailResponse getCase(UUID caseId) {
        return toDetail(findCase(caseId));
    }

    @Transactional
    public InvestigationCaseDetailResponse assign(
            UUID caseId,
            String assignee,
            String actor) {

        InvestigationCase investigationCase = findCaseForUpdate(caseId);
        investigationCase.assignTo(assignee);
        investigationCaseRepository.saveAndFlush(investigationCase);

        recordEvent(
                investigationCase,
                InvestigationEventType.ASSIGNED,
                actor,
                "Assigned to " + investigationCase.getAssignedTo() + "."
        );

        return toDetail(investigationCase);
    }

    @Transactional
    public InvestigationCaseDetailResponse addNote(
            UUID caseId,
            String note,
            String actor) {

        InvestigationCase investigationCase = findCaseForUpdate(caseId);
        investigationCase.recordNote();
        investigationCaseRepository.saveAndFlush(investigationCase);

        recordEvent(
                investigationCase,
                InvestigationEventType.NOTE_ADDED,
                actor,
                requireNote(note)
        );

        return toDetail(investigationCase);
    }

    @Transactional
    public InvestigationCaseDetailResponse resolve(
            UUID caseId,
            InvestigationResolution resolution,
            String notes,
            String actor) {

        String normalizedNotes = requireNote(notes);
        InvestigationCase investigationCase = findCaseForUpdate(caseId);
        investigationCase.resolve(resolution);
        investigationCaseRepository.saveAndFlush(investigationCase);

        recordEvent(
                investigationCase,
                InvestigationEventType.RESOLVED,
                actor,
                "Resolved as " + resolution.name() + ": " + normalizedNotes
        );

        return toDetail(investigationCase);
    }

    private InvestigationCase createCase(
            RiskDecision decision,
            InvestigationCaseSource source,
            String actor,
            String description) {

        UUID riskDecisionId = decision.getRiskDecisionId();
        if (investigationCaseRepository.existsByRiskDecision_RiskDecisionId(
                riskDecisionId)) {
            throw new IllegalStateException(
                    "An investigation case already exists for risk decision "
                            + riskDecisionId + ".");
        }

        InvestigationCase investigationCase =
                new InvestigationCase(decision, source);

        try {
            investigationCase = investigationCaseRepository.saveAndFlush(
                    investigationCase);
        } catch (DataIntegrityViolationException exception) {
            throw new IllegalStateException(
                    "An investigation case already exists for risk decision "
                            + riskDecisionId + ".",
                    exception
            );
        }

        recordEvent(
                investigationCase,
                InvestigationEventType.CASE_CREATED,
                actor,
                description
        );

        return investigationCase;
    }

    private void recordEvent(
            InvestigationCase investigationCase,
            InvestigationEventType eventType,
            String actor,
            String description) {

        eventRepository.saveAndFlush(
                new InvestigationCaseEvent(
                        investigationCase,
                        eventType,
                        actor,
                        description
                )
        );
    }

    private InvestigationCase findCase(UUID caseId) {
        return investigationCaseRepository.findById(caseId)
                .orElseThrow(() -> new InvestigationCaseNotFoundException(caseId));
    }

    private InvestigationCase findCaseForUpdate(UUID caseId) {
        return investigationCaseRepository.findByIdForUpdate(caseId)
                .orElseThrow(() -> new InvestigationCaseNotFoundException(caseId));
    }

    private InvestigationCaseDetailResponse toDetail(
            InvestigationCase investigationCase) {

        RiskDecision decision = investigationCase.getRiskDecision();
        return new InvestigationCaseDetailResponse(
                InvestigationCaseSummaryResponse.from(investigationCase),
                InvestigationTransactionSnapshotResponse.from(
                        decision.getTransaction()),
                decision.getExplanation(),
                riskRuleMatchRepository
                        .findByRiskDecisionOrderByCreatedAtAsc(decision)
                        .stream()
                        .map(InvestigationRuleMatchResponse::from)
                        .toList(),
                eventRepository
                        .findByInvestigationCase_InvestigationCaseIdOrderByCreatedAtAsc(
                                investigationCase.getInvestigationCaseId())
                        .stream()
                        .map(InvestigationCaseEventResponse::from)
                        .toList()
        );
    }

    private String requireNote(String note) {
        if (note == null || note.isBlank()) {
            throw new IllegalArgumentException("Investigation note is required.");
        }
        String normalized = note.strip();
        if (normalized.length() > 4000) {
            throw new IllegalArgumentException(
                    "Investigation note cannot exceed 4000 characters.");
        }
        return normalized;
    }
}
