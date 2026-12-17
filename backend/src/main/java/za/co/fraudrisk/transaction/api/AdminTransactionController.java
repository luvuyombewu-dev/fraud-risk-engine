package za.co.fraudrisk.transaction.api;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import za.co.fraudrisk.transaction.application.TransactionQueryService;
import za.co.fraudrisk.transaction.domain.TransactionStatus;

@RestController
@RequestMapping("/api/v1/admin/transactions")
@PreAuthorize("hasRole('RISK_ADMIN')")
public class AdminTransactionController {

    private final TransactionQueryService transactionQueryService;

    public AdminTransactionController(TransactionQueryService transactionQueryService) {
        this.transactionQueryService = transactionQueryService;
    }

    @GetMapping
    public Page<TransactionResponse> listTransactions(
            @RequestParam(required = false) TransactionStatus status,
            @RequestParam(required = false) UUID customerId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant fromOccurredAt,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant throughOccurredAt,
            @PageableDefault(size = 25, sort = "occurredAt", direction = Sort.Direction.DESC)
            Pageable pageable) {

        return transactionQueryService.search(
                status, customerId, fromOccurredAt, throughOccurredAt, pageable);
    }
}
