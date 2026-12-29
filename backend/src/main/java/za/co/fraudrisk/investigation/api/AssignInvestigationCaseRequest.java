package za.co.fraudrisk.investigation.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AssignInvestigationCaseRequest(

        @NotBlank(message = "Assignee is required.")
        @Size(max = 128, message = "Assignee cannot exceed 128 characters.")
        String assignedTo
) {
}
