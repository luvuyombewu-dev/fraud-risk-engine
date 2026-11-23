package za.co.fraudrisk.risk.api;

import java.util.List;

import org.springframework.data.domain.Page;

public record RuleSetVersionPageResponse(
        List<RuleSetVersionResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {

    public RuleSetVersionPageResponse {
        content = List.copyOf(content);
    }

    public static RuleSetVersionPageResponse from(
            Page<RuleSetVersionResponse> result) {

        return new RuleSetVersionPageResponse(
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