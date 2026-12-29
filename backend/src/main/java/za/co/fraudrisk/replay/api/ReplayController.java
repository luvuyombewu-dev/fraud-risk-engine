package za.co.fraudrisk.replay.api;

import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import za.co.fraudrisk.replay.application.ReplayService;

@RestController
@RequestMapping("/api/v1/admin/replays")
@PreAuthorize("hasRole('RISK_ADMIN')")
public class ReplayController {

    private final ReplayService replayService;

    public ReplayController(ReplayService replayService) {
        this.replayService = replayService;
    }

    @PostMapping
    public ResponseEntity<ReplayRunResponse> createReplay(
            @Valid @RequestBody CreateReplayRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(replayService.run(request));
    }

    @GetMapping
    public Page<ReplayRunResponse> listReplays(
            @PageableDefault(size = 25, sort = "createdAt") Pageable pageable) {
        return replayService.listRuns(pageable);
    }

    @GetMapping("/{replayRunId}")
    public ReplayRunResponse getReplay(@PathVariable UUID replayRunId) {
        return replayService.getRun(replayRunId);
    }

    @GetMapping("/{replayRunId}/results")
    public Page<ReplayResultResponse> getReplayResults(
            @PathVariable UUID replayRunId,
            @PageableDefault(size = 50, sort = "evaluatedAt") Pageable pageable) {
        return replayService.getResults(replayRunId, pageable);
    }
}
