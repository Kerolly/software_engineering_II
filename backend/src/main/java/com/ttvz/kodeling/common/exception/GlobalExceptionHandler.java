package com.ttvz.kodeling.common.exception;

import jakarta.validation.ConstraintViolationException;
import java.net.URI;
import java.util.Comparator;
import java.util.List;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final URI VALIDATION_TYPE = URI.create("https://kodeling/errors/validation");
    private static final URI BAD_REQUEST_TYPE = URI.create("https://kodeling/errors/bad-request");
    private static final URI NOT_FOUND_TYPE = URI.create("https://kodeling/errors/not-found");
    private static final URI CONFLICT_TYPE = URI.create("https://kodeling/errors/conflict");
    private static final URI INTERNAL_TYPE = URI.create("https://kodeling/errors/internal");

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
        MethodArgumentNotValidException ex,
        HttpHeaders headers,
        HttpStatusCode status,
        WebRequest request) {
        List<FieldViolation> errors = ex.getBindingResult().getFieldErrors().stream()
            .map(error -> new FieldViolation(
                error.getField(),
                error.getDefaultMessage() != null ? error.getDefaultMessage() : "invalid value"))
            .sorted(Comparator.comparing(FieldViolation::field).thenComparing(FieldViolation::message))
            .toList();

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, "One or more fields are invalid");
        problem.setType(VALIDATION_TYPE);
        problem.setTitle("Validation failed");
        problem.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(problem);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
        HttpMessageNotReadableException ex,
        HttpHeaders headers,
        HttpStatusCode status,
        WebRequest request) {
        for (Throwable cause = ex.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof RequestTooLargeException) {
                return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE).body(requestTooLarge());
            }
        }
        return ResponseEntity.badRequest().body(
            buildProblem(HttpStatus.BAD_REQUEST, BAD_REQUEST_TYPE, "Bad request", "Malformed request body"));
    }

    /** Also written by RequestBodyLimitFilter, which runs before the controllers. */
    public static ProblemDetail requestTooLarge() {
        return buildProblem(HttpStatus.CONTENT_TOO_LARGE, URI.create("https://kodeling/errors/request-too-large"),
            "Request too large", "The request body is too large");
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(
        MissingServletRequestParameterException ex,
        HttpHeaders headers,
        HttpStatusCode status,
        WebRequest request) {
        String detail = "Missing required parameter '" + ex.getParameterName() + "'";
        return ResponseEntity.badRequest().body(
            buildProblem(HttpStatus.BAD_REQUEST, BAD_REQUEST_TYPE, "Bad request", detail));
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
        TypeMismatchException ex,
        HttpHeaders headers,
        HttpStatusCode status,
        WebRequest request) {
        String paramName = ex instanceof MethodArgumentTypeMismatchException mismatch
            ? mismatch.getName()
            : ex.getPropertyName();
        String detail = paramName != null
            ? "Invalid value for parameter '" + paramName + "'"
            : "Invalid parameter value";
        return ResponseEntity.badRequest().body(
            buildProblem(HttpStatus.BAD_REQUEST, BAD_REQUEST_TYPE, "Bad request", detail));
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(
        NoResourceFoundException ex,
        HttpHeaders headers,
        HttpStatusCode status,
        WebRequest request) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(
            buildProblem(HttpStatus.NOT_FOUND, NOT_FOUND_TYPE, "Not found", "Resource not found"));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
        List<FieldViolation> errors = ex.getConstraintViolations().stream()
            .map(violation -> new FieldViolation(
                violation.getPropertyPath().toString(),
                violation.getMessage()))
            .sorted(Comparator.comparing(FieldViolation::field).thenComparing(FieldViolation::message))
            .toList();

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, "One or more fields are invalid");
        problem.setType(VALIDATION_TYPE);
        problem.setTitle("Validation failed");
        problem.setProperty("errors", errors);
        return problem;
    }

    /** A parameter that is not valid UTF-8 (Tomcat) or contains a NUL character (the firewall). */
    @ExceptionHandler({InvalidParameterException.class, RequestRejectedException.class})
    public ProblemDetail handleInvalidCharacters(RuntimeException ex) {
        return buildProblem(HttpStatus.BAD_REQUEST, BAD_REQUEST_TYPE, "Bad request",
            "The request contains characters that are not allowed");
    }

    @ExceptionHandler(BadRequestException.class)
    public ProblemDetail handleBadRequest(BadRequestException ex) {
        String detail = ex.getMessage() != null ? ex.getMessage() : "Invalid request";
        return buildProblem(HttpStatus.BAD_REQUEST, BAD_REQUEST_TYPE, "Bad request", detail);
    }

    @ExceptionHandler(SubmissionLimitException.class)
    public ResponseEntity<ProblemDetail> handleSubmissionLimit(SubmissionLimitException ex) {
        boolean busy = ex.getStatus() == HttpStatus.SERVICE_UNAVAILABLE;
        ProblemDetail problem = buildProblem(ex.getStatus(),
            URI.create("https://kodeling/errors/" + (busy ? "grader-busy" : "rate-limited")),
            busy ? "Grader busy" : "Too many submissions", ex.getMessage());
        return ResponseEntity.status(ex.getStatus())
            .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfterSeconds()))
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problem);
    }

    @ExceptionHandler(ProblemLockedException.class)
    public ProblemDetail handleProblemLocked(ProblemLockedException ex) {
        return buildProblem(HttpStatus.FORBIDDEN, URI.create("https://kodeling/errors/problem-locked"),
            "Problem locked", ex.getMessage());
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        String detail = ex.getMessage() != null ? ex.getMessage() : "Resource not found";
        return buildProblem(HttpStatus.NOT_FOUND, NOT_FOUND_TYPE, "Not found", detail);
    }

    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException ex) {
        String detail = ex.getMessage() != null ? ex.getMessage() : "Conflict with current state";
        return buildProblem(HttpStatus.CONFLICT, CONFLICT_TYPE, "Conflict", detail);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        return buildProblem(HttpStatus.FORBIDDEN, URI.create("https://kodeling/errors/forbidden"),
            "Forbidden", "Access denied");
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        LOG.error("Unhandled exception", ex);
        return buildProblem(
            HttpStatus.INTERNAL_SERVER_ERROR,
            INTERNAL_TYPE,
            "Internal server error",
            "An unexpected error occurred");
    }

    private static ProblemDetail buildProblem(HttpStatus status, URI type, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(type);
        problem.setTitle(title);
        return problem;
    }

    @ExceptionHandler(TimeZoneChangeConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ProblemDetail handleTimeZoneChangeConflict(
        TimeZoneChangeConflictException ex
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            HttpStatus.CONFLICT, ex.getMessage()
        );

        problem.setType(URI.create("https://kodeling/errors/conflict"));

        return problem;
    }

    @ExceptionHandler(PasswordChangeException.class)
    public ResponseEntity<ProblemDetail> handlePasswordChange(
        PasswordChangeException ex
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            ex.getStatus(),
            ex.getMessage()
        );

        problem.setType(
            URI.create("https://kodeling/errors/" + ex.getType())
        );

        ResponseEntity.BodyBuilder response = ResponseEntity
            .status(ex.getStatus())
            .contentType(MediaType.APPLICATION_PROBLEM_JSON);

        if (ex.getStatus() == HttpStatus.UNAUTHORIZED) {
            response.header(
                HttpHeaders.WWW_AUTHENTICATE,
                "Bearer error=\"invalid_token\""
            );
        }

        return response.body(problem);
    }
}
