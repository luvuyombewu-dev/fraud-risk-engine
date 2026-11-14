package za.co.fraudrisk.risk.api;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import za.co.fraudrisk.risk.application.RiskEvaluationService;

@RestController
@RequestMapping("/api/v1/transactions")
public class RiskEvaluationController {

    private final RiskEvaluationService riskEvaluationService;

    public RiskEvaluationController(
            RiskEvaluationService riskEvaluationService) {

        this.riskEvaluationService = riskEvaluationService;
    }

    @PostMapping("/{transactionId}/evaluate")
    public ResponseEntity<RiskEvaluationResponse> evaluate(
            @PathVariable UUID transactionId) {

        return ResponseEntity.ok(
                RiskEvaluationResponse.from(
                        riskEvaluationService.evaluate(transactionId)
                )
        );
    }
}
