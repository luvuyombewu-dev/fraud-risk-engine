package za.co.fraudrisk.risk.api;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import za.co.fraudrisk.risk.application.RuleSetVersionAdminService;

@RestController
@RequestMapping("/api/v1/admin/risk-rule-sets")
public class RuleSetVersionAdminController {

    private final RuleSetVersionAdminService ruleSetVersionAdminService;

    public RuleSetVersionAdminController(
            RuleSetVersionAdminService ruleSetVersionAdminService) {

        this.ruleSetVersionAdminService = ruleSetVersionAdminService;
    }

    @PostMapping
    public ResponseEntity<RuleSetVersionResponse> createDraft(
            @Valid @RequestBody CreateRuleSetVersionRequest request,
            Authentication authentication) {

        RuleSetVersionResponse response =
                ruleSetVersionAdminService.createDraft(
                        request,
                        authentication.getName()
                );

        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{ruleSetVersionId}")
                .buildAndExpand(response.ruleSetVersionId())
                .toUri();

        return ResponseEntity.created(location).body(response);
    }

    @GetMapping("/{ruleSetVersionId}")
    public ResponseEntity<RuleSetVersionResponse> getVersion(
            @PathVariable UUID ruleSetVersionId) {

        return ResponseEntity.ok(
                ruleSetVersionAdminService.getVersion(ruleSetVersionId)
        );
    }

    @GetMapping
    public ResponseEntity<RuleSetVersionPageResponse> listVersions(
            @PageableDefault(
                    size = 20,
                    sort = "versionNumber",
                    direction = Sort.Direction.DESC
            )
            Pageable pageable) {

        Page<RuleSetVersionResponse> result =
                ruleSetVersionAdminService.listVersions(pageable);

        return ResponseEntity.ok(
                RuleSetVersionPageResponse.from(result)
        );
    }
}