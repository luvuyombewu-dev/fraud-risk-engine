package za.co.fraudrisk.transaction.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionStatus;

public interface TransactionRepository extends JpaRepository<Transaction, UUID>,
        JpaSpecificationExecutor<Transaction> {

    Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

    /**
     * Serializes requests using the same idempotency key across application
     * instances. The PostgreSQL transaction-scoped lock is released on commit
     * or rollback, before the next request checks for the existing transaction.
     */
    @Query(
            value = "SELECT 1 FROM pg_advisory_xact_lock(hashtextextended(:idempotencyKey, 0))",
            nativeQuery = true
    )
    Integer lockIdempotencyKey(
            @Param("idempotencyKey") String idempotencyKey);

    long countByStatus(TransactionStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT transaction
            FROM Transaction transaction
            WHERE transaction.transactionId = :transactionId
            """)
    Optional<Transaction> findByIdForUpdate(
            @Param("transactionId") UUID transactionId);

    long countByCustomer_CustomerIdAndOccurredAtBetween(
            UUID customerId,
            Instant from,
            Instant through);

    long countByInstrumentTokenAndOccurredAtBetween(
            String instrumentToken,
            Instant from,
            Instant through);

    long countByDeviceFingerprintAndOccurredAtBetween(
            String deviceFingerprint,
            Instant from,
            Instant through);

    @Query("""
            SELECT transaction.transactionId
            FROM Transaction transaction
            WHERE transaction.customer.customerId = :customerId
              AND transaction.occurredAt BETWEEN :from AND :through
            """)
    List<UUID> findTransactionIdsForCustomerWithin(
            @Param("customerId") UUID customerId,
            @Param("from") Instant from,
            @Param("through") Instant through);

    @Query("""
            SELECT transaction.transactionId
            FROM Transaction transaction
            WHERE transaction.instrumentToken = :instrumentToken
              AND transaction.occurredAt BETWEEN :from AND :through
            """)
    List<UUID> findTransactionIdsForInstrumentWithin(
            @Param("instrumentToken") String instrumentToken,
            @Param("from") Instant from,
            @Param("through") Instant through);

    @Query("""
            SELECT transaction.transactionId
            FROM Transaction transaction
            WHERE transaction.deviceFingerprint = :deviceFingerprint
              AND transaction.occurredAt BETWEEN :from AND :through
            """)
    List<UUID> findTransactionIdsForDeviceWithin(
            @Param("deviceFingerprint") String deviceFingerprint,
            @Param("from") Instant from,
            @Param("through") Instant through);

    List<Transaction>
            findByCustomer_CustomerIdAndOccurredAtBetweenOrderByOccurredAtDesc(
                    UUID customerId,
                    Instant from,
                    Instant through);

    List<Transaction>
            findByInstrumentTokenAndOccurredAtBetweenOrderByOccurredAtDesc(
                    String instrumentToken,
                    Instant from,
                    Instant through);

    List<Transaction>
            findByDeviceFingerprintAndOccurredAtBetweenOrderByOccurredAtDesc(
                    String deviceFingerprint,
                    Instant from,
                    Instant through);

    long countByStatusAndOccurredAtBetween(
            TransactionStatus status,
            Instant from,
            Instant through);

    Page<Transaction> findByStatusAndOccurredAtBetweenOrderByOccurredAtAscTransactionIdAsc(
            TransactionStatus status,
            Instant from,
            Instant through,
            Pageable pageable);
}
