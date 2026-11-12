
package za.co.fraudrisk.shared.web;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import org.springframework.web.bind.MethodArgumentNotValidException;

import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import za.co.fraudrisk.customer.application.CustomerNotFoundException;
import za.co.fraudrisk.customer.application.DuplicateCustomerReferenceException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(CustomerNotFoundException.class)
    public ProblemDetail handleCustomerNotFound(
            CustomerNotFoundException exception
    ) {

        return createProblem(
                HttpStatus.NOT_FOUND,
                "Customer not found",
                exception.getMessage()
        );
    }

    @ExceptionHandler(DuplicateCustomerReferenceException.class)
    public ProblemDetail handleDuplicateCustomer(
            DuplicateCustomerReferenceException exception
    ) {

        return createProblem(
                HttpStatus.CONFLICT,
                "Duplicate customer",
                exception.getMessage()
        );
    }

    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail handleInvalidState(
            IllegalStateException exception
    ) {

        return createProblem(
                HttpStatus.CONFLICT,
                "Invalid customer state",
                exception.getMessage()
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(
            IllegalArgumentException exception
    ) {

        return createProblem(
                HttpStatus.BAD_REQUEST,
                "Invalid request",
                exception.getMessage()
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidationErrors(
            MethodArgumentNotValidException exception
    ) {

        Map<String, String> errors = new LinkedHashMap<>();

        exception.getBindingResult().getFieldErrors().forEach(error ->
                errors.putIfAbsent(
                        error.getField(),
                        error.getDefaultMessage() == null
                                ? "Invalid value."
                                : error.getDefaultMessage()
                )
        );

        ProblemDetail problem = createProblem(
                HttpStatus.BAD_REQUEST,
                "Request validation failed",
                "One or more request fields are invalid."
        );

        problem.setProperty("errors", errors);

        return problem;
    }

    private ProblemDetail createProblem(
            HttpStatus status,
            String title,
            String detail
    ) {

        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(status, detail);

        problem.setTitle(title);

        return problem;
    }
}
