package za.co.fraudrisk.velocity;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import za.co.fraudrisk.customer.domain.Customer;
import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.infrastructure.TransactionRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VelocityRiskServiceTest {

    private static final long MAX_WINDOW_SECONDS = 86_400L;

    private StringRedisTemplate redisTemplate;
    private TransactionRepository transactionRepository;
    private ZSetOperations<String, String> sortedSetOperations;
    private VelocityRiskService velocityRiskService;

    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        transactionRepository = mock(TransactionRepository.class);
        sortedSetOperations = mock(ZSetOperations.class);

        when(redisTemplate.opsForZSet()).thenReturn(sortedSetOperations);

        velocityRiskService = new VelocityRiskService(
                redisTemplate,
                transactionRepository,
                MAX_WINDOW_SECONDS);
    }


    @Test
    void replayVelocityEvaluationUsesPostgresWithoutReadingOrRepairingRedis() {
        Instant now = Instant.parse("2026-11-30T10:00:00.123456Z");
        UUID customerId = UUID.randomUUID();
        UUID currentId = UUID.randomUUID();
        UUID previousId = UUID.randomUUID();

        Transaction current = transaction(
                currentId, customerId, now,
                new BigDecimal("250.00"), "ZAR", "REPLAY-INSTRUMENT", "REPLAY-DEVICE");
        Transaction previous = history(
                previousId, now.minusSeconds(30),
                new BigDecimal("100.00"), "ZAR");

        when(transactionRepository
                .findByCustomer_CustomerIdAndOccurredAtBetweenOrderByOccurredAtDesc(
                        eq(customerId), eq(now.minusSeconds(300)), eq(now)))
                .thenReturn(List.of(current, previous));

        VelocityEvaluationContext context = velocityRiskService.evaluateForReplay(
                current,
                List.of(rule("customerTransactionCount", 300)));

        assertEquals(
                new BigDecimal("2"),
                context.valueFor(new VelocityMetricKey(
                        VelocityMetric.CUSTOMER_TRANSACTION_COUNT, 300)).orElseThrow());

        verify(sortedSetOperations, never()).rangeByScore(anyString(), anyDouble(), anyDouble());
        verify(sortedSetOperations, never()).add(anyString(), anyString(), anyDouble());
        verify(redisTemplate, never()).delete(anyString());
    }

    @Test
    void rebuildsAnIncompleteRedisIndexFromPostgresAndCountsCurrentTransactionOnce() {
        Instant now = Instant.parse("2026-11-30T10:00:00.123456Z");
        UUID customerId = UUID.randomUUID();
        UUID currentId = UUID.randomUUID();
        UUID previousId = UUID.randomUUID();

        Transaction current = transaction(
                currentId, customerId, now, new BigDecimal("250.00"), "ZAR",
                "INSTRUMENT-1", "DEVICE-1");
        Transaction previous = history(
                previousId, now.minusSeconds(30),
                new BigDecimal("100.00"), "ZAR");

        when(sortedSetOperations.rangeByScore(anyString(), anyDouble(), anyDouble()))
                .thenReturn(Set.of());
        when(transactionRepository.findTransactionIdsForCustomerWithin(
                eq(customerId), eq(now.minusSeconds(300)), eq(now)))
                .thenReturn(List.of(currentId, previousId));
        when(transactionRepository
                .findByCustomer_CustomerIdAndOccurredAtBetweenOrderByOccurredAtDesc(
                        eq(customerId), eq(now.minusSeconds(MAX_WINDOW_SECONDS)), eq(now)))
                .thenReturn(List.of(current, previous));
        when(sortedSetOperations.add(anyString(), anyString(), anyDouble()))
                .thenReturn(Boolean.TRUE);

        VelocityEvaluationContext context = velocityRiskService.evaluate(
                current,
                List.of(rule("customerTransactionCount", 300)));

        assertEquals(
                new BigDecimal("2"),
                context.valueFor(new VelocityMetricKey(
                        VelocityMetric.CUSTOMER_TRANSACTION_COUNT, 300)).orElseThrow());

        verify(redisTemplate).delete(anyString());
        verify(transactionRepository)
                .findTransactionIdsForCustomerWithin(
                        customerId, now.minusSeconds(300), now);
        verify(transactionRepository)
                .findByCustomer_CustomerIdAndOccurredAtBetweenOrderByOccurredAtDesc(
                        customerId, now.minusSeconds(MAX_WINDOW_SECONDS), now);
    }

    @Test
    void repairsRedisWhenEntryCountMatchesButTransactionIdentitiesDiffer() {
        Instant now = Instant.parse("2026-11-30T10:00:00.123456Z");
        UUID customerId = UUID.randomUUID();
        UUID currentId = UUID.randomUUID();
        UUID previousId = UUID.randomUUID();
        UUID staleId = UUID.randomUUID();

        Transaction current = transaction(
                currentId, customerId, now, new BigDecimal("200.00"), "ZAR",
                "INSTRUMENT-2", "DEVICE-2");
        Transaction previous = history(
                previousId, now.minusSeconds(20),
                new BigDecimal("100.00"), "ZAR");

        Set<String> cachedMembers = Set.of(
                member(currentId, new BigDecimal("200.00"), "ZAR", now),
                member(staleId, new BigDecimal("100.00"), "ZAR", now.minusSeconds(20)));

        when(sortedSetOperations.rangeByScore(anyString(), anyDouble(), anyDouble()))
                .thenReturn(cachedMembers);
        when(transactionRepository.findTransactionIdsForCustomerWithin(
                eq(customerId), eq(now.minusSeconds(300)), eq(now)))
                .thenReturn(List.of(currentId, previousId));
        when(transactionRepository
                .findByCustomer_CustomerIdAndOccurredAtBetweenOrderByOccurredAtDesc(
                        eq(customerId), eq(now.minusSeconds(MAX_WINDOW_SECONDS)), eq(now)))
                .thenReturn(List.of(current, previous));
        when(sortedSetOperations.add(anyString(), anyString(), anyDouble()))
                .thenReturn(Boolean.TRUE);

        VelocityEvaluationContext context = velocityRiskService.evaluate(
                current,
                List.of(rule("customerTransactionCount", 300)));

        assertEquals(
                new BigDecimal("2"),
                context.valueFor(new VelocityMetricKey(
                        VelocityMetric.CUSTOMER_TRANSACTION_COUNT, 300)).orElseThrow());
        verify(redisTemplate).delete(anyString());
    }

    @Test
    void usesMatchingCachedIdentitiesAndQueriesOnlyTheRequiredWindow() {
        Instant now = Instant.parse("2026-11-30T10:00:00.123456Z");
        Instant boundary = now.minusSeconds(60);
        Instant justOutside = boundary.minusNanos(1_000);
        UUID customerId = UUID.randomUUID();
        UUID currentId = UUID.randomUUID();
        UUID boundaryId = UUID.randomUUID();
        UUID outsideId = UUID.randomUUID();

        Transaction current = transaction(
                currentId, customerId, now, new BigDecimal("200.00"), "ZAR",
                "INSTRUMENT-3", "DEVICE-3");

        String currentMember = member(
                currentId, new BigDecimal("200.00"), "ZAR", now);
        String boundaryMember = member(
                boundaryId, new BigDecimal("100.00"), "ZAR", boundary);
        String outsideMember = member(
                outsideId, new BigDecimal("100.00"), "ZAR", justOutside);

        when(sortedSetOperations.rangeByScore(anyString(), anyDouble(), anyDouble()))
                .thenReturn(Set.of(currentMember, boundaryMember, outsideMember));
        when(transactionRepository.findTransactionIdsForCustomerWithin(
                eq(customerId), eq(boundary), eq(now)))
                .thenReturn(List.of(currentId, boundaryId));

        VelocityEvaluationContext context = velocityRiskService.evaluate(
                current,
                List.of(rule("customerTransactionCount", 60)));

        assertEquals(
                new BigDecimal("2"),
                context.valueFor(new VelocityMetricKey(
                        VelocityMetric.CUSTOMER_TRANSACTION_COUNT, 60)).orElseThrow());

        verify(transactionRepository)
                .findTransactionIdsForCustomerWithin(customerId, boundary, now);
        verify(transactionRepository, never())
                .findByCustomer_CustomerIdAndOccurredAtBetweenOrderByOccurredAtDesc(
                        eq(customerId), any(), any());
        verify(redisTemplate, never()).delete(anyString());
    }

    @Test
    void fallsBackToPostgresWhenRedisIsUnavailable() {
        Instant now = Instant.parse("2026-11-30T10:00:00.123456Z");
        UUID customerId = UUID.randomUUID();
        UUID currentId = UUID.randomUUID();

        Transaction current = transaction(
                currentId, customerId, now,
                new BigDecimal("200.00"), "ZAR", "INSTRUMENT-4", "DEVICE-4");
        Transaction previous = history(
                UUID.randomUUID(), now.minusSeconds(15),
                new BigDecimal("100.00"), "ZAR");

        when(sortedSetOperations.rangeByScore(anyString(), anyDouble(), anyDouble()))
                .thenThrow(new DataAccessResourceFailureException("Redis unavailable"));
        when(transactionRepository
                .findByCustomer_CustomerIdAndOccurredAtBetweenOrderByOccurredAtDesc(
                        eq(customerId), eq(now.minusSeconds(300)), eq(now)))
                .thenReturn(List.of(current, previous));

        VelocityEvaluationContext context = velocityRiskService.evaluate(
                current,
                List.of(rule("customerTransactionCount", 300)));

        assertEquals(
                new BigDecimal("2"),
                context.valueFor(new VelocityMetricKey(
                        VelocityMetric.CUSTOMER_TRANSACTION_COUNT, 300)).orElseThrow());

        verify(transactionRepository)
                .findByCustomer_CustomerIdAndOccurredAtBetweenOrderByOccurredAtDesc(
                        customerId, now.minusSeconds(300), now);
        verify(transactionRepository, never())
                .findTransactionIdsForCustomerWithin(any(), any(), any());
    }

    @Test
    void calculatesCustomerAmountRatioUsingSameCurrencyHistory() {
        Instant now = Instant.parse("2026-11-30T10:00:00.123456Z");
        UUID customerId = UUID.randomUUID();
        UUID currentId = UUID.randomUUID();
        UUID previousId = UUID.randomUUID();

        Transaction current = transaction(
                currentId, customerId, now,
                new BigDecimal("250.00"), "ZAR", "INSTRUMENT-5", "DEVICE-5");
        Transaction previous = history(
                previousId, now.minusSeconds(10),
                new BigDecimal("100.00"), "ZAR");

        when(sortedSetOperations.rangeByScore(anyString(), anyDouble(), anyDouble()))
                .thenReturn(Set.of());
        when(transactionRepository.findTransactionIdsForCustomerWithin(
                eq(customerId), eq(now.minusSeconds(3_600)), eq(now)))
                .thenReturn(List.of(currentId, previousId));
        when(transactionRepository
                .findByCustomer_CustomerIdAndOccurredAtBetweenOrderByOccurredAtDesc(
                        eq(customerId), eq(now.minusSeconds(MAX_WINDOW_SECONDS)), eq(now)))
                .thenReturn(List.of(current, previous));
        when(sortedSetOperations.add(anyString(), anyString(), anyDouble()))
                .thenReturn(Boolean.TRUE);

        VelocityEvaluationContext context = velocityRiskService.evaluate(
                current,
                List.of(rule("customerAmountRatio", 3_600)));

        assertEquals(
                0,
                new BigDecimal("2.5").compareTo(context.valueFor(
                        new VelocityMetricKey(
                                VelocityMetric.CUSTOMER_AMOUNT_RATIO, 3_600))
                        .orElseThrow()));
    }

    @Test
    void calculatesInstrumentAndDeviceVelocityIndependently() {
        Instant now = Instant.parse("2026-11-30T10:00:00.123456Z");
        UUID customerId = UUID.randomUUID();
        UUID currentId = UUID.randomUUID();
        UUID instrumentPreviousId = UUID.randomUUID();
        UUID devicePreviousOneId = UUID.randomUUID();
        UUID devicePreviousTwoId = UUID.randomUUID();

        Transaction current = transaction(
                currentId, customerId, now,
                new BigDecimal("100.00"), "ZAR", "INSTRUMENT-6", "DEVICE-6");
        Transaction instrumentHistory = history(
                instrumentPreviousId, now.minusSeconds(20),
                new BigDecimal("80.00"), "ZAR");
        Transaction deviceHistoryOne = history(
                devicePreviousOneId, now.minusSeconds(30),
                new BigDecimal("80.00"), "ZAR");
        Transaction deviceHistoryTwo = history(
                devicePreviousTwoId, now.minusSeconds(10),
                new BigDecimal("90.00"), "ZAR");

        when(sortedSetOperations.rangeByScore(anyString(), anyDouble(), anyDouble()))
                .thenReturn(Set.of());
        when(transactionRepository.findTransactionIdsForInstrumentWithin(
                eq("INSTRUMENT-6"), eq(now.minusSeconds(300)), eq(now)))
                .thenReturn(List.of(currentId, instrumentPreviousId));
        when(transactionRepository.findTransactionIdsForDeviceWithin(
                eq("DEVICE-6"), eq(now.minusSeconds(300)), eq(now)))
                .thenReturn(List.of(currentId, devicePreviousOneId, devicePreviousTwoId));
        when(transactionRepository
                .findByInstrumentTokenAndOccurredAtBetweenOrderByOccurredAtDesc(
                        eq("INSTRUMENT-6"), eq(now.minusSeconds(MAX_WINDOW_SECONDS)), eq(now)))
                .thenReturn(List.of(current, instrumentHistory));
        when(transactionRepository
                .findByDeviceFingerprintAndOccurredAtBetweenOrderByOccurredAtDesc(
                        eq("DEVICE-6"), eq(now.minusSeconds(MAX_WINDOW_SECONDS)), eq(now)))
                .thenReturn(List.of(current, deviceHistoryOne, deviceHistoryTwo));
        when(sortedSetOperations.add(anyString(), anyString(), anyDouble()))
                .thenReturn(Boolean.TRUE);

        VelocityEvaluationContext context = velocityRiskService.evaluate(
                current,
                List.of(
                        rule("instrumentTransactionCount", 300),
                        rule("deviceTransactionCount", 300)));

        assertEquals(
                new BigDecimal("2"),
                context.valueFor(new VelocityMetricKey(
                        VelocityMetric.INSTRUMENT_TRANSACTION_COUNT, 300)).orElseThrow());
        assertEquals(
                new BigDecimal("3"),
                context.valueFor(new VelocityMetricKey(
                        VelocityMetric.DEVICE_TRANSACTION_COUNT, 300)).orElseThrow());
    }

    @Test
    void recordsTheFullInstantInRedisMembers() {
        Instant occurredAt = Instant.parse("2026-11-30T10:00:00.123456Z");
        TransactionActivityRecordedEvent event = new TransactionActivityRecordedEvent(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "SYNTHETIC-INSTRUMENT",
                "SYNTHETIC-DEVICE",
                new BigDecimal("125.4500"),
                "ZAR",
                occurredAt);

        when(sortedSetOperations.add(anyString(), anyString(), anyDouble()))
                .thenReturn(Boolean.TRUE);

        velocityRiskService.record(event);

        var memberCaptor = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(sortedSetOperations, times(3))
                .add(anyString(), memberCaptor.capture(), anyDouble());
        assertTrue(memberCaptor.getAllValues().stream()
                .allMatch(member -> member.endsWith("|" + occurredAt)));
    }

    private RiskRule rule(String field, long windowSeconds) {
        RiskRule rule = mock(RiskRule.class);
        ObjectNode configuration = JsonNodeFactory.instance.objectNode();
        configuration.put("field", field);
        configuration.put("windowSeconds", windowSeconds);
        when(rule.getConditionConfig()).thenReturn(configuration);
        when(rule.getRuleCode()).thenReturn("TEST_" + field.toUpperCase());
        return rule;
    }

    private Transaction transaction(
            UUID transactionId,
            UUID customerId,
            Instant occurredAt,
            BigDecimal amount,
            String currency,
            String instrumentToken,
            String deviceFingerprint) {

        Transaction transaction = mock(Transaction.class);
        Customer customer = mock(Customer.class);
        when(customer.getCustomerId()).thenReturn(customerId);
        when(transaction.getTransactionId()).thenReturn(transactionId);
        when(transaction.getCustomer()).thenReturn(customer);
        when(transaction.getOccurredAt()).thenReturn(occurredAt);
        when(transaction.getAmount()).thenReturn(amount);
        when(transaction.getCurrency()).thenReturn(currency);
        when(transaction.getInstrumentToken()).thenReturn(instrumentToken);
        when(transaction.getDeviceFingerprint()).thenReturn(deviceFingerprint);
        return transaction;
    }

    private Transaction history(
            UUID transactionId,
            Instant occurredAt,
            BigDecimal amount,
            String currency) {

        Transaction transaction = mock(Transaction.class);
        when(transaction.getTransactionId()).thenReturn(transactionId);
        when(transaction.getOccurredAt()).thenReturn(occurredAt);
        when(transaction.getAmount()).thenReturn(amount);
        when(transaction.getCurrency()).thenReturn(currency);
        return transaction;
    }

    private String member(
            UUID transactionId,
            BigDecimal amount,
            String currency,
            Instant occurredAt) {

        return transactionId
                + "|" + amount.toPlainString()
                + "|" + currency
                + "|" + occurredAt;
    }
}
