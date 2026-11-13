package za.co.fraudrisk.transaction.api;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import za.co.fraudrisk.transaction.application.CreateTransactionCommand;
import za.co.fraudrisk.transaction.application.TransactionService;
import za.co.fraudrisk.transaction.domain.Transaction;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

    private final TransactionService transactionService;

    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    @PostMapping
    public ResponseEntity<TransactionResponse> create(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateTransactionRequest request) {

        CreateTransactionCommand command = new CreateTransactionCommand(
                request.customerId(),
                request.externalReference(),
                request.instrumentToken(),
                request.deviceFingerprint(),
                request.merchantReference(),
                request.amount(),
                request.currency(),
                request.countryCode(),
                request.channel(),
                request.occurredAt()
        );

        Transaction transaction = transactionService.create(
                idempotencyKey,
                command
        );

        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{transactionId}")
                .buildAndExpand(transaction.getTransactionId())
                .toUri();

        return ResponseEntity.created(location)
                .body(TransactionResponse.from(transaction));
    }

    @GetMapping("/{transactionId}")
    public ResponseEntity<TransactionResponse> getById(
            @PathVariable UUID transactionId) {

        Transaction transaction =
                transactionService.getById(transactionId);

        return ResponseEntity.ok(
                TransactionResponse.from(transaction)
        );
    }
}