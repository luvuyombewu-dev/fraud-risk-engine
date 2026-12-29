package za.co.fraudrisk.shared.web;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import za.co.fraudrisk.customer.application.CustomerNotFoundException;
import za.co.fraudrisk.customer.application.DuplicateCustomerReferenceException;
import za.co.fraudrisk.investigation.application.InvestigationCaseNotFoundException;
import za.co.fraudrisk.investigation.application.InvestigationRiskDecisionNotFoundException;
import za.co.fraudrisk.risk.application.DuplicateRiskRuleCodeException;
import za.co.fraudrisk.risk.application.InvalidRiskRuleException;
import za.co.fraudrisk.risk.application.NoActiveRuleSetException;
import za.co.fraudrisk.risk.application.NoEnabledRiskRulesException;
import za.co.fraudrisk.risk.application.NoPublishedRuleSetException;
import za.co.fraudrisk.risk.application.RiskRuleNotFoundException;
import za.co.fraudrisk.risk.application.RuleSetValidationFailedException;
import za.co.fraudrisk.risk.application.RuleSetVersionNotFoundException;
import za.co.fraudrisk.risk.application.TransactionAlreadyEvaluatedException;
import za.co.fraudrisk.transaction.application.IdempotencyKeyConflictException;
import za.co.fraudrisk.transaction.application.InactiveCustomerException;
import za.co.fraudrisk.transaction.application.TransactionNotFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(CustomerNotFoundException.class)
    public ProblemDetail handleCustomerNotFound(CustomerNotFoundException exception) {
        return createProblem(HttpStatus.NOT_FOUND, "Customer not found", exception.getMessage());
    }

    @ExceptionHandler(TransactionNotFoundException.class)
    public ProblemDetail handleTransactionNotFound(TransactionNotFoundException exception) {
        return createProblem(HttpStatus.NOT_FOUND, "Transaction not found", exception.getMessage());
    }

    @ExceptionHandler(InvestigationCaseNotFoundException.class)
    public ProblemDetail handleInvestigationCaseNotFound(
            InvestigationCaseNotFoundException exception) {
        return createProblem(
                HttpStatus.NOT_FOUND,
                "Investigation case not found",
                exception.getMessage());
    }

    @ExceptionHandler(InvestigationRiskDecisionNotFoundException.class)
    public ProblemDetail handleInvestigationRiskDecisionNotFound(
            InvestigationRiskDecisionNotFoundException exception) {
        return createProblem(
                HttpStatus.NOT_FOUND,
                "Risk decision not found",
                exception.getMessage());
    }

    @ExceptionHandler(DuplicateCustomerReferenceException.class)
    public ProblemDetail handleDuplicateCustomer(DuplicateCustomerReferenceException exception) {
        return createProblem(HttpStatus.CONFLICT, "Duplicate customer", exception.getMessage());
    }

    @ExceptionHandler(IdempotencyKeyConflictException.class)
    public ProblemDetail handleIdempotencyConflict(IdempotencyKeyConflictException exception) {
        return createProblem(HttpStatus.CONFLICT, "Idempotency key conflict", exception.getMessage());
    }

    @ExceptionHandler(InactiveCustomerException.class)
    public ProblemDetail handleInactiveCustomer(InactiveCustomerException exception) {
        return createProblem(HttpStatus.CONFLICT, "Inactive customer", exception.getMessage());
    }

    @ExceptionHandler(TransactionAlreadyEvaluatedException.class)
    public ProblemDetail handleAlreadyEvaluated(TransactionAlreadyEvaluatedException exception) {
        return createProblem(HttpStatus.CONFLICT, "Transaction cannot be evaluated", exception.getMessage());
    }

    @ExceptionHandler({
            NoPublishedRuleSetException.class,
            NoEnabledRiskRulesException.class,
            InvalidRiskRuleException.class
    })
    public ProblemDetail handleRiskConfigurationUnavailable(RuntimeException exception) {
        return createProblem(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Risk evaluation unavailable",
                "The published risk configuration cannot currently be evaluated.");
    }

    @ExceptionHandler(NoActiveRuleSetException.class)
    public ProblemDetail handleNoActiveRuleSet(NoActiveRuleSetException exception) {
        return createProblem(
                HttpStatus.NOT_FOUND,
                "No active rule-set version",
                exception.getMessage());
    }

    @ExceptionHandler(RuleSetValidationFailedException.class)
    public ProblemDetail handleRuleSetValidationFailed(
            RuleSetValidationFailedException exception) {
        ProblemDetail problem = createProblem(
                HttpStatus.UNPROCESSABLE_ENTITY,
                "Risk rule-set validation failed",
                exception.getMessage());
        problem.setProperty("validation", exception.getValidation());
        return problem;
    }

    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail handleInvalidState(IllegalStateException exception) {
        return createProblem(
                HttpStatus.CONFLICT,
                "Invalid state transition",
                exception.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(IllegalArgumentException exception) {
        return createProblem(HttpStatus.BAD_REQUEST, "Invalid request", exception.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidationErrors(MethodArgumentNotValidException exception) {
        Map<String, String> errors = new LinkedHashMap<>();
        exception.getBindingResult()
                .getFieldErrors()
                .forEach(error -> errors.putIfAbsent(
                        error.getField(),
                        error.getDefaultMessage() == null ? "Invalid value." : error.getDefaultMessage()));

        ProblemDetail problem = createProblem(
                HttpStatus.BAD_REQUEST,
                "Request validation failed",
                "One or more request fields are invalid.");
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(RuleSetVersionNotFoundException.class)
    public ProblemDetail handleRuleSetVersionNotFound(RuleSetVersionNotFoundException exception) {
        return createProblem(
                HttpStatus.NOT_FOUND,
                "Rule-set version not found",
                exception.getMessage());
    }

    @ExceptionHandler(RiskRuleNotFoundException.class)
    public ProblemDetail handleRiskRuleNotFound(RiskRuleNotFoundException exception) {
        return createProblem(HttpStatus.NOT_FOUND, "Risk rule not found", exception.getMessage());
    }

    @ExceptionHandler(DuplicateRiskRuleCodeException.class)
    public ProblemDetail handleDuplicateRiskRuleCode(DuplicateRiskRuleCodeException exception) {
        return createProblem(
                HttpStatus.CONFLICT,
                "Duplicate risk rule code",
                exception.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpectedException(Exception exception) {
        log.error("Unhandled request failure", exception);
        return createProblem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Internal server error",
                "An unexpected server error occurred.");
    }

    private ProblemDetail createProblem(HttpStatus status, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        return problem;
    }
}
