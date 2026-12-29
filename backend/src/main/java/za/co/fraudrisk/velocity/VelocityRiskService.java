package za.co.fraudrisk.velocity;

import java.math.BigDecimal;
import java.math.MathContext;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;

import za.co.fraudrisk.risk.application.InvalidRiskRuleException;
import za.co.fraudrisk.risk.domain.RiskRule;
import za.co.fraudrisk.transaction.domain.Transaction;
import za.co.fraudrisk.transaction.infrastructure.TransactionRepository;

/**
 * Builds velocity metrics from persisted transaction attempts.
 *
 * PostgreSQL remains the source of truth. Redis stores sorted-set indexes to
 * accelerate rolling-window reads. Each cache read is reconciled against the
 * transaction identities returned by PostgreSQL for that exact window. A
 * mismatch repairs the retained Redis index from PostgreSQL.
 */
@Service
public class VelocityRiskService {

    private static final Logger log = LoggerFactory.getLogger(VelocityRiskService.class);
    private static final String KEY_PREFIX = "fraud-risk:velocity:v4:";
    private static final long KEY_TTL_BUFFER_SECONDS = 60;

    private final StringRedisTemplate redisTemplate;
    private final TransactionRepository transactionRepository;
    private final long maxWindowSeconds;

    public VelocityRiskService(
            StringRedisTemplate redisTemplate,
            TransactionRepository transactionRepository,
            @Value("${fraud-risk.velocity.max-window-seconds:2592000}")
            long maxWindowSeconds) {

        if (maxWindowSeconds < 1) {
            throw new IllegalArgumentException(
                    "Maximum velocity window must be positive.");
        }

        this.redisTemplate = Objects.requireNonNull(
                redisTemplate, "Redis template is required.");
        this.transactionRepository = Objects.requireNonNull(
                transactionRepository, "Transaction repository is required.");
        this.maxWindowSeconds = maxWindowSeconds;
    }

    public VelocityEvaluationContext evaluate(
            Transaction transaction,
            List<RiskRule> rules) {
        return evaluate(transaction, rules, true);
    }

    /**
     * Evaluates historical replay velocity from PostgreSQL only.
     *
     * Replay timestamps can be older than the live Redis retention window.
     * Rebuilding a live sorted-set index from historical data would discard
     * newer activity, so replay must never read or repair the live cache.
     */
    public VelocityEvaluationContext evaluateForReplay(
            Transaction transaction,
            List<RiskRule> rules) {
        return evaluate(transaction, rules, false);
    }

    private VelocityEvaluationContext evaluate(
            Transaction transaction,
            List<RiskRule> rules,
            boolean useRedis) {

        Objects.requireNonNull(transaction, "Transaction is required.");
        Objects.requireNonNull(rules, "Risk rules are required.");

        Map<VelocityMetricKey, Boolean> requiredMetrics = new LinkedHashMap<>();
        Map<VelocityMetric.Scope, Long> requiredWindows =
                new EnumMap<>(VelocityMetric.Scope.class);

        for (RiskRule rule : rules) {
            JsonNode configuration = rule.getConditionConfig();
            JsonNode fieldNode = configuration.get("field");

            if (fieldNode == null || !fieldNode.isString()) {
                continue;
            }

            VelocityMetric metric = VelocityMetric.find(fieldNode.stringValue())
                    .orElse(null);
            if (metric == null) {
                continue;
            }

            JsonNode windowNode = configuration.get("windowSeconds");
            if (windowNode == null || !windowNode.isIntegralNumber()) {
                continue; // The rule evaluator reports the configuration error.
            }

            long windowSeconds = windowNode.longValue();
            if (windowSeconds < 1 || windowSeconds > maxWindowSeconds) {
                throw new InvalidRiskRuleException(
                        "Invalid risk rule " + rule.getRuleCode()
                                + ": Velocity window must be between 1 and "
                                + maxWindowSeconds + " seconds.");
            }

            VelocityMetricKey key = new VelocityMetricKey(metric, windowSeconds);
            requiredMetrics.put(key, Boolean.TRUE);
            requiredWindows.merge(metric.scope(), windowSeconds, Math::max);
        }

        if (requiredMetrics.isEmpty()) {
            return VelocityEvaluationContext.empty();
        }

        Map<VelocityMetric.Scope, List<Activity>> activities =
                new EnumMap<>(VelocityMetric.Scope.class);

        // Load only the largest window actually required for each scope.
        requiredWindows.forEach((scope, window) -> {
            Instant through = transaction.getOccurredAt();
            Instant from = through.minusSeconds(window);
            List<Activity> scopedActivities = useRedis
                    ? loadActivities(transaction, scope, window)
                    : toActivities(loadFromDatabase(transaction, scope, from, through));
            activities.put(scope, scopedActivities);
        });

        Map<VelocityMetricKey, BigDecimal> values = new HashMap<>();
        Instant transactionTime = transaction.getOccurredAt();

        for (VelocityMetricKey key : requiredMetrics.keySet()) {
            if (key.metric().scope() == VelocityMetric.Scope.DEVICE
                    && (transaction.getDeviceFingerprint() == null
                            || transaction.getDeviceFingerprint().isBlank())) {
                continue;
            }

            Instant cutoff = transactionTime.minusSeconds(key.windowSeconds());
            List<Activity> previous = activities.get(key.metric().scope()).stream()
                    .filter(activity -> !activity.transactionId().equals(
                            transaction.getTransactionId()))
                    .filter(activity -> !activity.occurredAt().isBefore(cutoff))
                    .filter(activity -> !activity.occurredAt().isAfter(transactionTime))
                    .toList();

            switch (key.metric()) {
                case CUSTOMER_TRANSACTION_COUNT,
                     INSTRUMENT_TRANSACTION_COUNT,
                     DEVICE_TRANSACTION_COUNT -> values.put(
                        key,
                        BigDecimal.valueOf(previous.size() + 1L));
                case CUSTOMER_AMOUNT_RATIO -> calculateAmountRatio(
                        transaction, previous).ifPresent(value -> values.put(key, value));
            }
        }

        return new VelocityEvaluationContext(values);
    }

    /**
     * Called by the AFTER_COMMIT listener. Redis ZADD is idempotent because
     * each sorted-set member contains the transaction UUID.
     */
    public void record(TransactionActivityRecordedEvent event) {
        Objects.requireNonNull(event, "Transaction activity event is required.");

        Instant retentionCutoff = event.occurredAt().minusSeconds(maxWindowSeconds);
        long expiresIn = Math.addExact(maxWindowSeconds, KEY_TTL_BUFFER_SECONDS);

        addActivity(
                VelocityMetric.Scope.CUSTOMER,
                event.customerId().toString(),
                event,
                retentionCutoff,
                expiresIn);

        addActivity(
                VelocityMetric.Scope.INSTRUMENT,
                event.instrumentToken(),
                event,
                retentionCutoff,
                expiresIn);

        if (event.deviceFingerprint() != null && !event.deviceFingerprint().isBlank()) {
            addActivity(
                    VelocityMetric.Scope.DEVICE,
                    event.deviceFingerprint(),
                    event,
                    retentionCutoff,
                    expiresIn);
        }
    }

    private void addActivity(
            VelocityMetric.Scope scope,
            String identifier,
            TransactionActivityRecordedEvent event,
            Instant retentionCutoff,
            long expiresIn) {

        String key = redisKey(scope, identifier);
        redisTemplate.opsForZSet().add(
                key,
                encode(
                        event.transactionId(),
                        event.amount(),
                        event.currency(),
                        event.occurredAt()),
                event.occurredAt().toEpochMilli());

        redisTemplate.opsForZSet().removeRangeByScore(
                key,
                0D,
                retentionCutoff.toEpochMilli() - 1D);

        redisTemplate.expire(key, Duration.ofSeconds(expiresIn));
    }

    private List<Activity> loadActivities(
            Transaction transaction,
            VelocityMetric.Scope scope,
            long windowSeconds) {

        String identifier = identifierFor(transaction, scope);
        if (identifier == null || identifier.isBlank()) {
            return List.of();
        }

        Instant through = transaction.getOccurredAt();
        Instant from = through.minusSeconds(windowSeconds);
        String key = redisKey(scope, identifier);

        List<Activity> cached;
        try {
            cached = readActivities(key, from, through);
        } catch (DataAccessException exception) {
            log.warn(
                    "Redis velocity lookup failed; using PostgreSQL history for transaction {}",
                    transaction.getTransactionId());
            return loadRequestedWindowFromDatabase(
                    transaction, scope, from, through);
        }

        // Compare identities, not just counts. Equal cardinalities can still
        // conceal one missing Redis record and one unrelated stale record.
        Set<UUID> databaseIds = findTransactionIdsFromDatabase(
                transaction, scope, from, through);
        if (hasSameIdentities(cached, databaseIds)) {
            return withoutCurrentTransaction(cached, transaction.getTransactionId());
        }

        log.info(
                "Repairing Redis velocity index for scope {} and transaction {} "
                        + "(Redis entries: {}, PostgreSQL entries: {}).",
                scope,
                transaction.getTransactionId(),
                cached.size(),
                databaseIds.size());

        // Rebuild the full retention window so a short-window evaluation does
        // not truncate data needed by a later, longer-window evaluation.
        Instant retentionFrom = through.minusSeconds(maxWindowSeconds);
        List<Activity> retained = toActivities(
                loadFromDatabase(transaction, scope, retentionFrom, through));

        try {
            replaceIndex(key, retained);
        } catch (DataAccessException exception) {
            log.warn(
                    "Could not repair Redis velocity index for transaction {}; "
                            + "using PostgreSQL history for this evaluation.",
                    transaction.getTransactionId());
        }

        return retained.stream()
                .filter(activity -> !activity.occurredAt().isBefore(from))
                .filter(activity -> !activity.occurredAt().isAfter(through))
                .filter(activity -> !activity.transactionId().equals(
                        transaction.getTransactionId()))
                .toList();
    }

    private List<Activity> loadRequestedWindowFromDatabase(
            Transaction transaction,
            VelocityMetric.Scope scope,
            Instant from,
            Instant through) {

        return withoutCurrentTransaction(
                toActivities(loadFromDatabase(transaction, scope, from, through)),
                transaction.getTransactionId());
    }

    private Set<UUID> findTransactionIdsFromDatabase(
            Transaction transaction,
            VelocityMetric.Scope scope,
            Instant from,
            Instant through) {

        UUID customerId = transaction.getCustomer().getCustomerId();

        List<UUID> ids = switch (scope) {
            case CUSTOMER -> transactionRepository
                    .findTransactionIdsForCustomerWithin(customerId, from, through);
            case INSTRUMENT -> transactionRepository
                    .findTransactionIdsForInstrumentWithin(
                            transaction.getInstrumentToken(), from, through);
            case DEVICE -> transaction.getDeviceFingerprint() == null
                    ? List.of()
                    : transactionRepository.findTransactionIdsForDeviceWithin(
                            transaction.getDeviceFingerprint(), from, through);
        };

        return Set.copyOf(ids);
    }

    private boolean hasSameIdentities(
            List<Activity> cached,
            Set<UUID> databaseIds) {

        Set<UUID> cachedIds = cached.stream()
                .map(Activity::transactionId)
                .collect(Collectors.toCollection(HashSet::new));

        return cachedIds.size() == cached.size()
                && cachedIds.equals(databaseIds);
    }

    private List<Activity> readActivities(
            String key,
            Instant from,
            Instant through) {

        Set<String> members = redisTemplate.opsForZSet().rangeByScore(
                key,
                from.toEpochMilli(),
                through.toEpochMilli());

        if (members == null || members.isEmpty()) {
            return List.of();
        }

        List<Activity> activities = new ArrayList<>(members.size());
        for (String member : members) {
            Activity activity = decode(member);
            if (activity != null
                    && !activity.occurredAt().isBefore(from)
                    && !activity.occurredAt().isAfter(through)) {
                activities.add(activity);
            }
        }

        return List.copyOf(activities);
    }

    private List<Transaction> loadFromDatabase(
            Transaction transaction,
            VelocityMetric.Scope scope,
            Instant from,
            Instant through) {

        UUID customerId = transaction.getCustomer().getCustomerId();

        return switch (scope) {
            case CUSTOMER -> transactionRepository
                    .findByCustomer_CustomerIdAndOccurredAtBetweenOrderByOccurredAtDesc(
                            customerId, from, through);
            case INSTRUMENT -> transactionRepository
                    .findByInstrumentTokenAndOccurredAtBetweenOrderByOccurredAtDesc(
                            transaction.getInstrumentToken(), from, through);
            case DEVICE -> transaction.getDeviceFingerprint() == null
                    ? List.of()
                    : transactionRepository
                            .findByDeviceFingerprintAndOccurredAtBetweenOrderByOccurredAtDesc(
                                    transaction.getDeviceFingerprint(), from, through);
        };
    }

    private void replaceIndex(String key, List<Activity> activities) {
        redisTemplate.delete(key);

        for (Activity activity : activities) {
            redisTemplate.opsForZSet().add(
                    key,
                    encode(
                            activity.transactionId(),
                            activity.amount(),
                            activity.currency(),
                            activity.occurredAt()),
                    activity.occurredAt().toEpochMilli());
        }

        if (!activities.isEmpty()) {
            redisTemplate.expire(
                    key,
                    Duration.ofSeconds(maxWindowSeconds + KEY_TTL_BUFFER_SECONDS));
        }
    }

    private List<Activity> withoutCurrentTransaction(
            List<Activity> activities,
            UUID currentTransactionId) {

        return activities.stream()
                .filter(activity -> !activity.transactionId().equals(currentTransactionId))
                .toList();
    }

    private List<Activity> toActivities(List<Transaction> transactions) {
        return transactions.stream()
                .map(transaction -> new Activity(
                        transaction.getTransactionId(),
                        transaction.getAmount(),
                        transaction.getCurrency(),
                        transaction.getOccurredAt()))
                .toList();
    }

    private java.util.Optional<BigDecimal> calculateAmountRatio(
            Transaction current,
            List<Activity> previous) {

        List<Activity> sameCurrency = previous.stream()
                .filter(activity -> activity.currency().equals(current.getCurrency()))
                .toList();

        if (sameCurrency.isEmpty()) {
            return java.util.Optional.empty();
        }

        BigDecimal total = sameCurrency.stream()
                .map(Activity::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal average = total.divide(
                BigDecimal.valueOf(sameCurrency.size()),
                MathContext.DECIMAL64);

        if (average.signum() <= 0) {
            return java.util.Optional.empty();
        }

        return java.util.Optional.of(
                current.getAmount().divide(average, MathContext.DECIMAL64));
    }

    private String identifierFor(
            Transaction transaction,
            VelocityMetric.Scope scope) {

        return switch (scope) {
            case CUSTOMER -> transaction.getCustomer().getCustomerId().toString();
            case INSTRUMENT -> transaction.getInstrumentToken();
            case DEVICE -> transaction.getDeviceFingerprint();
        };
    }

    private String redisKey(VelocityMetric.Scope scope, String identifier) {
        return KEY_PREFIX
                + scope.name().toLowerCase(Locale.ROOT)
                + ":"
                + sha256(identifier);
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    private String encode(
            UUID transactionId,
            BigDecimal amount,
            String currency,
            Instant occurredAt) {

        // ISO-8601 Instant retains PostgreSQL's microsecond timestamp precision.
        return transactionId
                + "|" + amount.toPlainString()
                + "|" + currency
                + "|" + occurredAt;
    }

    private Activity decode(String member) {
        try {
            String[] fields = member.split("\\|", 4);
            if (fields.length != 4) {
                return null;
            }

            return new Activity(
                    UUID.fromString(fields[0]),
                    new BigDecimal(fields[1]),
                    fields[2],
                    Instant.parse(fields[3]));
        } catch (IllegalArgumentException exception) {
            log.warn("Ignoring malformed Redis velocity member.");
            return null;
        }
    }

    private record Activity(
            UUID transactionId,
            BigDecimal amount,
            String currency,
            Instant occurredAt) {

        private Activity {
            Objects.requireNonNull(transactionId, "Transaction ID is required.");
            Objects.requireNonNull(amount, "Transaction amount is required.");
            Objects.requireNonNull(currency, "Transaction currency is required.");
            Objects.requireNonNull(occurredAt, "Transaction time is required.");
        }
    }
}
