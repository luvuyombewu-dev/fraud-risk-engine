package za.co.fraudrisk;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import za.co.fraudrisk.customer.domain.Customer;
import za.co.fraudrisk.customer.infrastructure.CustomerRepository;
import za.co.fraudrisk.transaction.application.CreateTransactionCommand;
import za.co.fraudrisk.transaction.application.TransactionService;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.domain.TransactionChannel;
import za.co.fraudrisk.transaction.infrastructure.TransactionRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class TransactionIdempotencyConcurrencyTest {

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private TransactionService transactionService;

    @Test
    void concurrentIdenticalRequestsReturnTheSameTransaction() throws Exception {
        UUID customerId = new TransactionTemplate(transactionManager).execute(status ->
                customerRepository.saveAndFlush(
                        new Customer("IDEMP-CONCURRENT-" + UUID.randomUUID()))
                        .getCustomerId());
        assertNotNull(customerId);

        String idempotencyKey = "IDEMP-CONCURRENT-" + UUID.randomUUID();
        CreateTransactionCommand command = new CreateTransactionCommand(
                customerId,
                "EXT-" + UUID.randomUUID(),
                "TOKEN-" + UUID.randomUUID(),
                "DEVICE-CONCURRENT-001",
                "MERCHANT-CONCURRENT-001",
                new BigDecimal("425.50"),
                "ZAR",
                "ZA",
                TransactionChannel.CARD,
                Instant.parse("2026-12-20T10:15:30.123456Z"));

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Transaction> first = executor.submit(() -> {
                ready.countDown();
                assertTrue(start.await(10, TimeUnit.SECONDS));
                return transactionService.create(idempotencyKey, command);
            });
            Future<Transaction> second = executor.submit(() -> {
                ready.countDown();
                assertTrue(start.await(10, TimeUnit.SECONDS));
                return transactionService.create(idempotencyKey, command);
            });

            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            Transaction firstResult = first.get(30, TimeUnit.SECONDS);
            Transaction secondResult = second.get(30, TimeUnit.SECONDS);

            assertEquals(
                    firstResult.getTransactionId(),
                    secondResult.getTransactionId());
            assertEquals(
                    firstResult.getTransactionId(),
                    transactionRepository.findByIdempotencyKey(idempotencyKey)
                            .orElseThrow()
                            .getTransactionId());
        } finally {
            executor.shutdownNow();
        }
    }
}
