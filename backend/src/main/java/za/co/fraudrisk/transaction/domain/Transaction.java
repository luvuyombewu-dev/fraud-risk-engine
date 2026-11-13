package za.co.fraudrisk.transaction.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import za.co.fraudrisk.customer.domain.Customer;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "transactions")
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "transaction_id")
    private UUID transactionId;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 128)
    private String idempotencyKey;

    @Column(name = "external_reference", length = 100)
    private String externalReference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Column(name = "instrument_token", nullable = false, length = 128)
    private String instrumentToken;

    @Column(name = "device_fingerprint", length = 128)
    private String deviceFingerprint;

    @Column(name = "merchant_reference", length = 100)
    private String merchantReference;

    @Column(name = "amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "country_code", length = 2)
    private String countryCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 24)
    private TransactionChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TransactionStatus status;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    protected Transaction() {
        // Required by JPA.
    }

    public Transaction(
            String idempotencyKey,
            String externalReference,
            Customer customer,
            String instrumentToken,
            String deviceFingerprint,
            String merchantReference,
            BigDecimal amount,
            String currency,
            String countryCode,
            TransactionChannel channel,
            Instant occurredAt) {

        this.idempotencyKey = requireText(
                idempotencyKey, "Idempotency key", 128);

        this.externalReference = optionalText(
                externalReference, "External reference", 100);

        this.customer = Objects.requireNonNull(
                customer, "Customer is required.");

        this.instrumentToken = requireText(
                instrumentToken, "Instrument token", 128);

        this.deviceFingerprint = optionalText(
                deviceFingerprint, "Device fingerprint", 128);

        this.merchantReference = optionalText(
                merchantReference, "Merchant reference", 100);

        this.amount = validateAmount(amount);

        this.currency = requireText(currency, "Currency", 3);
        if (!this.currency.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException(
                    "Currency must contain three uppercase letters.");
        }

        this.countryCode = optionalText(countryCode, "Country code", 2);
        if (this.countryCode != null
                && !this.countryCode.matches("[A-Z]{2}")) {
            throw new IllegalArgumentException(
                    "Country code must contain two uppercase letters.");
        }

        this.channel = Objects.requireNonNull(
                channel, "Transaction channel is required.");

        this.status = TransactionStatus.RECEIVED;

        this.occurredAt = Objects.requireNonNull(
                occurredAt, "Transaction occurrence time is required.").truncatedTo(ChronoUnit.MICROS);

        this.receivedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    private static String requireText(
            String value, String field, int maxLength) {

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required.");
        }

        if (value.length() > maxLength) {
            throw new IllegalArgumentException(
                    field + " cannot exceed " + maxLength + " characters.");
        }

        return value;
    }

    private static String optionalText(
            String value, String field, int maxLength) {

        if (value == null || value.isBlank()) {
            return null;
        }

        if (value.length() > maxLength) {
            throw new IllegalArgumentException(
                    field + " cannot exceed " + maxLength + " characters.");
        }

        return value;
    }

    private static BigDecimal validateAmount(BigDecimal amount) {

        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Transaction amount must be greater than zero.");
        }

        BigDecimal normalized = amount.stripTrailingZeros();

        int integerDigits = normalized.precision() - normalized.scale();

        if (normalized.scale() > 4 || integerDigits > 15) {
            throw new IllegalArgumentException(
                    "Transaction amount exceeds NUMERIC(19,4) limits.");
        }

        return amount;
    }

    public void markEvaluated() {
        transition(TransactionStatus.EVALUATED);
    }

    public void markFailed() {
        transition(TransactionStatus.FAILED);
    }

    private void transition(TransactionStatus newStatus) {

        if (this.status != TransactionStatus.RECEIVED) {
            throw new IllegalStateException(
                    "Only received transactions can change status.");
        }

        this.status = newStatus;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getExternalReference() {
        return externalReference;
    }

    public Customer getCustomer() {
        return customer;
    }

    public String getInstrumentToken() {
        return instrumentToken;
    }

    public String getDeviceFingerprint() {
        return deviceFingerprint;
    }

    public String getMerchantReference() {
        return merchantReference;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public TransactionChannel getChannel() {
        return channel;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }
}