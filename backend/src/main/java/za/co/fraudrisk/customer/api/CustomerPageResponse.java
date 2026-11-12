
package za.co.fraudrisk.customer.api;

import java.util.List;

import org.springframework.data.domain.Page;

public record CustomerPageResponse(
        List<CustomerResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {

    public static CustomerPageResponse from(
            Page<CustomerResponse> result
    ) {

        return new CustomerPageResponse(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isFirst(),
                result.isLast()
        );
    }
}
