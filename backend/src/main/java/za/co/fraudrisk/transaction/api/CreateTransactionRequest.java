package za.co.fraudrisk.transaction.api;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import za.co.fraudrisk.transaction.domain.TransactionChannel;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CreateTransactionRequest(

        @NotNull(message = "Customer ID is required.")
        UUID customerId,

        @Size(max = 100, message = "External reference cannot exceed 100 characters.")
        String externalReference,

        @NotBlank(message = "Instrument token is required.")
        @Size(max = 128, message = "Instrument token cannot exceed 128 characters.")
        String instrumentToken,

        @Size(max = 128, message = "Device fingerprint cannot exceed 128 characters.")
        String deviceFingerprint,

        @Size(max = 100, message = "Merchant reference cannot exceed 100 characters.")
        String merchantReference,

        @NotNull(message = "Transaction amount is required.")
        @DecimalMin(value = "0.0001", message = "Amount must be greater than zero.")
        @Digits(integer = 15, fraction = 4, message = "Amount must fit NUMERIC(19,4).")
        BigDecimal amount,

        @NotBlank(message = "Currency is required.")
        @Pattern(regexp = "[A-Z]{3}", message = "Currency must contain three uppercase letters.")
        String currency,

        @Pattern(regexp = "[A-Z]{2}", message = "Country code must contain two uppercase letters.")
        String countryCode,

        @NotNull(message = "Transaction channel is required.")
        TransactionChannel channel,

        @NotNull(message = "Transaction occurrence time is required.")
        Instant occurredAt

) {
}