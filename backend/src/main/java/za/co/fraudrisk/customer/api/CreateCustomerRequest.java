
package za.co.fraudrisk.customer.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCustomerRequest(

        @NotBlank(message = "Customer reference is required.")
        @Size(
                max = 64,
                message = "Customer reference cannot exceed 64 characters."
        )
        String customerReference

) {
}
