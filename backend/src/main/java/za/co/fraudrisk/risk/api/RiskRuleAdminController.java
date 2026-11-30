package za.co.fraudrisk.risk.api;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import za.co.fraudrisk.risk.application.RiskRuleAdminService;

@RestController
@RequestMapping(
        "/api/v1/admin/risk-rule-sets/{ruleSetVersionId}/rules"
)
public class RiskRuleAdminController {

    private final RiskRuleAdminService riskRuleAdminService;

    public RiskRuleAdminController(
            RiskRuleAdminService riskRuleAdminService) {

        this.riskRuleAdminService = riskRuleAdminService;
    }

    @PostMapping
    public ResponseEntity<RiskRuleResponse> createRule(
            @PathVariable UUID ruleSetVersionId,
            @Valid @RequestBody CreateRiskRuleRequest request) {

        RiskRuleResponse response =
                riskRuleAdminService.createRule(
                        ruleSetVersionId,
                        request
                );

        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{riskRuleId}")
                .buildAndExpand(response.riskRuleId())
                .toUri();

        return ResponseEntity.created(location).body(response);
    }

    @GetMapping
    public ResponseEntity<List<RiskRuleResponse>> listRules(
            @PathVariable UUID ruleSetVersionId) {

        return ResponseEntity.ok(
                riskRuleAdminService.listRules(ruleSetVersionId)
        );
    }

    @GetMapping("/{riskRuleId}")
    public ResponseEntity<RiskRuleResponse> getRule(
            @PathVariable UUID ruleSetVersionId,
            @PathVariable UUID riskRuleId) {

        return ResponseEntity.ok(
                riskRuleAdminService.getRule(
                        ruleSetVersionId,
                        riskRuleId
                )
        );
    }

    @PutMapping("/{riskRuleId}")
    public ResponseEntity<RiskRuleResponse> updateRule(
            @PathVariable UUID ruleSetVersionId,
            @PathVariable UUID riskRuleId,
            @Valid @RequestBody UpdateRiskRuleRequest request) {

        return ResponseEntity.ok(
                riskRuleAdminService.updateRule(
                        ruleSetVersionId,
                        riskRuleId,
                        request
                )
        );
    }

    @PatchMapping("/{riskRuleId}/enabled")
    public ResponseEntity<RiskRuleResponse> updateEnabledStatus(
            @PathVariable UUID ruleSetVersionId,
            @PathVariable UUID riskRuleId,
            @Valid @RequestBody UpdateRiskRuleEnabledRequest request) {

        return ResponseEntity.ok(
                riskRuleAdminService.updateEnabledStatus(
                        ruleSetVersionId,
                        riskRuleId,
                        request
                )
        );
    }
}