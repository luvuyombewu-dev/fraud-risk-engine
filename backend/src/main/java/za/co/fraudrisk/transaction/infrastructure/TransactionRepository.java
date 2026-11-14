package za.co.fraudrisk.transaction.infrastructure;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import za.co.fraudrisk.transaction.domain.Transaction;

public interface TransactionRepository
        extends JpaRepository<Transaction, UUID> {

    Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT transaction
            FROM Transaction transaction
            WHERE transaction.transactionId = :transactionId
            """)
    Optional<Transaction> findByIdForUpdate(
            @Param("transactionId") UUID transactionId);
}
