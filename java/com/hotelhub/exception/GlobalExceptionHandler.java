package com.hotelhub.exception;

import com.hotelhub.common.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.InputStream;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ValidationException.class)
    public ResponseEntity<ApiResponse<Void>> validation(ValidationException ex) {
        return ResponseEntity.badRequest().body(ApiResponse.fail(ex.getMessage(), ex.getErrors()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> beanValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(error -> errors.put(error.getField(), error.getDefaultMessage()));
        return ResponseEntity.badRequest().body(ApiResponse.fail("Check the highlighted fields.", errors));
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> missing(ResourceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.fail(ex.getMessage()));
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public void missingPage(Exception ex, HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (request.getRequestURI() != null && request.getRequestURI().contains("/api/")) {
            response.setStatus(404);
            response.setContentType("application/json");
            response.getWriter().write("{\"success\":false,\"message\":\"That page was not found.\"}");
            return;
        }
        response.setStatus(404);
        response.setContentType("text/html;charset=UTF-8");
        ClassPathResource page = new ClassPathResource("static/html/not-found.html");
        try (InputStream in = page.getInputStream()) {
            in.transferTo(response.getOutputStream());
        }
    }

    @ExceptionHandler(BookingConflictException.class)
    public ResponseEntity<ApiResponse<Void>> conflict(BookingConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.fail(ex.getMessage()));
    }

    @ExceptionHandler(PaymentException.class)
    public ResponseEntity<ApiResponse<Void>> payment(PaymentException ex) {
        return ResponseEntity.unprocessableEntity().body(ApiResponse.fail(ex.getMessage()));
    }

    @ExceptionHandler({ForbiddenException.class, AccessDeniedException.class})
    public ResponseEntity<ApiResponse<Void>> forbidden(RuntimeException ex) {
        String message = ex instanceof ForbiddenException ? ex.getMessage() : "You do not have access to that.";
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ApiResponse.fail(message));
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiResponse<Void>> badLogin(BadCredentialsException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.fail(ex.getMessage()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> unreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest().body(ApiResponse.fail("The request body is not valid JSON."));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> tooLarge(MaxUploadSizeExceededException ex) {
        return ResponseEntity.badRequest().body(ApiResponse.fail("Images must be 5 MB or smaller."));
    }

    @ExceptionHandler(org.springframework.orm.ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ApiResponse<Void>> concurrent(org.springframework.orm.ObjectOptimisticLockingFailureException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiResponse.fail("Someone else just changed that record. Refresh and try again."));
    }

    @ExceptionHandler(DataAccessResourceFailureException.class)
    public ResponseEntity<ApiResponse<Void>> unavailable(DataAccessResourceFailureException ex) {
        log.error("Database unavailable", ex);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponse.fail("The hotel book is briefly unavailable. Try again in a moment."));
    }

    @ExceptionHandler({DataIntegrityViolationException.class, org.springframework.orm.jpa.JpaSystemException.class})
    public ResponseEntity<ApiResponse<Void>> database(RuntimeException ex) {
        String signal = sqlSignal(ex);
        if (signal != null) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.fail(signal));
        }
        String message = rootMessage(ex);
        if (message != null && message.contains("Duplicate entry")) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.fail("That value is already in use."));
        }
        log.error("Database error", ex);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ApiResponse.fail("The database rejected that change."));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> unexpected(Exception ex) {
        log.error("Unhandled error", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.fail("Something went wrong. Please try again."));
    }

    private String sqlSignal(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof SQLException sql && "45000".equals(sql.getSQLState())) {
                return sql.getMessage();
            }
            current = current.getCause();
        }
        return null;
    }

    private String rootMessage(Throwable ex) {
        Throwable current = ex;
        String message = ex.getMessage();
        while (current.getCause() != null) {
            current = current.getCause();
            if (current.getMessage() != null) {
                message = current.getMessage();
            }
        }
        return message;
    }
}
