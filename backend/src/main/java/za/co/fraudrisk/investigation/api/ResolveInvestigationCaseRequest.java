package za.co.fraudrisk.investigation.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import za.co.fraudrisk.investigation.domain.InvestigationResolution;

public record ResolveInvestigationCaseRequest(

        @NotNull(message = "Investigation resolution is required.")
        InvestigationResolution resolution,

        @NotBlank(message = "Resolution notes are required.")
        @Size(max = 4000, message = "Resolution notes cannot exceed 4000 characters.")
        String notes
) {
}
