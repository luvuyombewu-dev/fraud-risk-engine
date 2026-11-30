package za.co.fraudrisk.risk.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import tools.jackson.databind.JsonNode;

public record UpdateRiskRuleRequest(

        @NotBlank(message = "Rule name is required.")
        @Size(
                max = 120,
                message = "Rule name cannot exceed 120 characters."
        )
        String name,

        @Size(
                max = 2000,
                message = "Rule description cannot exceed 2000 characters."
        )
        String description,

        @NotNull(message = "Rule condition configuration is required.")
        JsonNode conditionConfig,

        @NotNull(message = "Rule score is required.")
        @Min(value = 0, message = "Rule score cannot be below zero.")
        @Max(value = 100, message = "Rule score cannot exceed 100.")
        Integer score
) {
}