package za.co.fraudrisk.investigation.api;

import java.net.URI;
import java.security.Principal;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import za.co.fraudrisk.investigation.application.InvestigationCaseService;
import za.co.fraudrisk.investigation.domain.InvestigationCaseStatus;

@RestController
@RequestMapping("/api/v1/admin/investigations")
public class InvestigationCaseController {

    private final InvestigationCaseService investigationCaseService;

    public InvestigationCaseController(
            InvestigationCaseService investigationCaseService) {

        this.investigationCaseService = investigationCaseService;
    }

    @GetMapping
    public ResponseEntity<Page<InvestigationCaseSummaryResponse>> listCases(
            @RequestParam(required = false) InvestigationCaseStatus status,
            @PageableDefault(
                    size = 20,
                    sort = "createdAt",
                    direction = Sort.Direction.DESC) Pageable pageable) {

        return ResponseEntity.ok(
                investigationCaseService.listCases(status, pageable));
    }

    @PostMapping("/decisions/{riskDecisionId}")
    public ResponseEntity<InvestigationCaseDetailResponse> openManually(
            @PathVariable UUID riskDecisionId,
            Principal principal) {

        UUID caseId = investigationCaseService.openManually(
                riskDecisionId,
                principal.getName()
        );

        URI location = ServletUriComponentsBuilder
                .fromCurrentContextPath()
                .path("/api/v1/admin/investigations/{caseId}")
                .buildAndExpand(caseId)
                .toUri();

        return ResponseEntity.created(location)
                .body(investigationCaseService.getCase(caseId));
    }

    @GetMapping("/{caseId}")
    public ResponseEntity<InvestigationCaseDetailResponse> getCase(
            @PathVariable UUID caseId) {

        return ResponseEntity.ok(investigationCaseService.getCase(caseId));
    }

    @PatchMapping("/{caseId}/assignment")
    public ResponseEntity<InvestigationCaseDetailResponse> assign(
            @PathVariable UUID caseId,
            @Valid @RequestBody AssignInvestigationCaseRequest request,
            Principal principal) {

        return ResponseEntity.ok(
                investigationCaseService.assign(
                        caseId,
                        request.assignedTo(),
                        principal.getName()
                )
        );
    }

    @PostMapping("/{caseId}/notes")
    public ResponseEntity<InvestigationCaseDetailResponse> addNote(
            @PathVariable UUID caseId,
            @Valid @RequestBody AddInvestigationNoteRequest request,
            Principal principal) {

        return ResponseEntity.ok(
                investigationCaseService.addNote(
                        caseId,
                        request.note(),
                        principal.getName()
                )
        );
    }

    @PostMapping("/{caseId}/resolve")
    public ResponseEntity<InvestigationCaseDetailResponse> resolve(
            @PathVariable UUID caseId,
            @Valid @RequestBody ResolveInvestigationCaseRequest request,
            Principal principal) {

        return ResponseEntity.ok(
                investigationCaseService.resolve(
                        caseId,
                        request.resolution(),
                        request.notes(),
                        principal.getName()
                )
        );
    }
}
