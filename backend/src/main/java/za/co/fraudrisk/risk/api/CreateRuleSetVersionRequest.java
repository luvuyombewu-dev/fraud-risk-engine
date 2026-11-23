package za.co.fraudrisk.risk.api;

import jakarta.validation.constraints.Size;

public record CreateRuleSetVersionRequest(

        @Size(
                max = 2000,
                message = "Description cannot exceed 2000 characters."
        )
        String description

) {
}