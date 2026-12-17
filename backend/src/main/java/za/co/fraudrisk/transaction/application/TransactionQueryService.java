package za.co.fraudrisk.transaction.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.criteria.Predicate;

import za.co.fraudrisk.transaction.api.TransactionResponse;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionStatus;
import za.co.fraudrisk.transaction.infrastructure.TransactionRepository;

@Service
public class TransactionQueryService {

    private final TransactionRepository transactionRepository;

    public TransactionQueryService(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> search(
            TransactionStatus status,
            UUID customerId,
            Instant fromOccurredAt,
            Instant throughOccurredAt,
            Pageable pageable) {

        if (fromOccurredAt != null && throughOccurredAt != null
                && fromOccurredAt.isAfter(throughOccurredAt)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "fromOccurredAt must be earlier than or equal to throughOccurredAt.");
        }

        Specification<Transaction> specification = (root, query, criteriaBuilder) -> {
            var predicates = new ArrayList<Predicate>();

            if (status != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), status));
            }
            if (customerId != null) {
                predicates.add(criteriaBuilder.equal(
                        root.get("customer").get("customerId"), customerId));
            }
            if (fromOccurredAt != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(
                        root.get("occurredAt"), fromOccurredAt));
            }
            if (throughOccurredAt != null) {
                predicates.add(criteriaBuilder.lessThanOrEqualTo(
                        root.get("occurredAt"), throughOccurredAt));
            }

            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };

        return transactionRepository.findAll(specification, pageable)
                .map(TransactionResponse::from);
    }
}
