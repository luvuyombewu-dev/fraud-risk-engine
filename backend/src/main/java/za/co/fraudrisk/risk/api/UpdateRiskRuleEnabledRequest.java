package za.co.fraudrisk.risk.api;

import jakarta.validation.constraints.NotNull;

public record UpdateRiskRuleEnabledRequest(

        @NotNull(message = "Enabled status is required.")
        Boolean enabled
) {
}