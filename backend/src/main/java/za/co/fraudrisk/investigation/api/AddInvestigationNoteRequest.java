package za.co.fraudrisk.investigation.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AddInvestigationNoteRequest(

        @NotBlank(message = "Investigation note is required.")
        @Size(max = 4000, message = "Investigation note cannot exceed 4000 characters.")
        String note
) {
}
