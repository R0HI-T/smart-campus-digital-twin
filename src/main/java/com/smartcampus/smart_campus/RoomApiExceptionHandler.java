package com.smartcampus.smart_campus;

import com.smartcampus.smart_campus.dto.ApiErrorResponse;
import com.smartcampus.smart_campus.exception.RoomApiException;
import com.smartcampus.smart_campus.exception.EquipmentAllocationException;
import com.smartcampus.smart_campus.exception.RoomBookingException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.time.Instant;
import java.util.Comparator;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class RoomApiExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(RoomApiExceptionHandler.class);

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiErrorResponse> handleAuthenticationFailure(
            AuthenticationException exception,
            HttpServletRequest request) {
        return response(
                HttpStatus.UNAUTHORIZED,
                "Invalid email or password.",
                request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(
            AccessDeniedException exception,
            HttpServletRequest request) {
        return response(HttpStatus.FORBIDDEN, "Access is denied.", request);
    }

    @ExceptionHandler(RoomApiException.class)
    public ResponseEntity<ApiErrorResponse> handleRoomApiException(
            RoomApiException exception,
            HttpServletRequest request) {
        HttpStatus status = switch (exception.getCode()) {
            case DUPLICATE_ROOM_NUMBER -> HttpStatus.CONFLICT;
            case ROOM_NOT_FOUND, LOCATION_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case UNSUPPORTED_OPERATION -> HttpStatus.BAD_REQUEST;
        };
        return response(status, exception.getMessage(), request);
    }

    @ExceptionHandler(EquipmentAllocationException.class)
    public ResponseEntity<ApiErrorResponse> handleEquipmentAllocationException(
            EquipmentAllocationException exception,
            HttpServletRequest request) {
        HttpStatus status = switch (exception.getCode()) {
            case EQUIPMENT_NOT_FOUND, LAB_NOT_FOUND, CURRENT_ALLOCATION_NOT_FOUND ->
                    HttpStatus.NOT_FOUND;
            case INVALID_LAB -> HttpStatus.BAD_REQUEST;
            case NO_ACTIVE_ALLOCATION, ALLOCATION_CONFLICT, EQUIPMENT_NOT_OPERATIONAL, SAME_LAB,
                    ALLOCATION_HISTORY_EXISTS, EQUIPMENT_LINKED_TO_COMPUTER ->
                    HttpStatus.CONFLICT;
        };
        return response(status, exception.getMessage(), request);
    }

    @ExceptionHandler(RoomBookingException.class)
    public ResponseEntity<ApiErrorResponse> handleRoomBookingException(
            RoomBookingException exception,
            HttpServletRequest request) {
        HttpStatus status = switch (exception.getCode()) {
            case ROOM_NOT_FOUND, BOOKING_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case INVALID_TIME_RANGE -> HttpStatus.BAD_REQUEST;
            case BOOKING_CONFLICT, BOOKING_NOT_RESCHEDULABLE,
                    BOOKING_CHANGED_DURING_RESCHEDULE, ROOM_HAS_BOOKING_HISTORY ->
                    HttpStatus.CONFLICT;
        };
        return response(status, exception.getMessage(), request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrityViolation(
            DataIntegrityViolationException exception,
            HttpServletRequest request) {
        return response(
                HttpStatus.CONFLICT,
                "The request conflicts with an existing database constraint.",
                request);
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<ApiErrorResponse> handleLockConflict(
            PessimisticLockingFailureException exception,
            HttpServletRequest request) {
        return response(
                HttpStatus.CONFLICT,
                "The resource is being updated by another request. Retry the operation.",
                request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidationFailure(
            MethodArgumentNotValidException exception,
            HttpServletRequest request) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .sorted(Comparator.comparing(FieldError::getField))
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .distinct()
                .collect(Collectors.joining("; "));
        if (message.isBlank()) {
            message = "Request validation failed.";
        }
        return response(HttpStatus.BAD_REQUEST, message, request);
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class,
            ConstraintViolationException.class
    })
    public ResponseEntity<ApiErrorResponse> handleInvalidRequest(
            Exception exception,
            HttpServletRequest request) {
        String message = exception instanceof HttpMessageNotReadableException
                ? "Request body is missing or malformed."
                : "A request parameter is invalid.";
        return response(HttpStatus.BAD_REQUEST, message, request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiErrorResponse> handleUnsupportedHttpMethod(
            HttpRequestMethodNotSupportedException exception,
            HttpServletRequest request) {
        return response(HttpStatus.METHOD_NOT_ALLOWED, exception.getMessage(), request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingResource(
            NoResourceFoundException exception,
            HttpServletRequest request) {
        return response(HttpStatus.NOT_FOUND, "The requested resource was not found.", request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpectedException(
            Exception exception,
            HttpServletRequest request) {
        logger.error("Unexpected error handling request {}", request.getRequestURI(), exception);
        return response(HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred.", request);
    }

    private ResponseEntity<ApiErrorResponse> response(
            HttpStatus status,
            String message,
            HttpServletRequest request) {
        ApiErrorResponse body = new ApiErrorResponse(
                Instant.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                request.getRequestURI());
        return ResponseEntity.status(status).body(body);
    }
}
