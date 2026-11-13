package za.co.fraudrisk.transaction.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import za.co.fraudrisk.transaction.domain.Transaction;

import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository
        extends JpaRepository<Transaction, UUID> {

    Optional<Transaction> findByIdempotencyKey(String idempotencyKey);
}