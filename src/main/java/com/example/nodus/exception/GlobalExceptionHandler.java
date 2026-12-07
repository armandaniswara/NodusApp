package com.example.nodus.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.OffsetDateTime;
import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpServletRequest request
    ) {
        List<ApiErrorResponse.FieldErrorDetail> details = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(this::toFieldErrorDetail)
                .toList();
        return build(HttpStatus.BAD_REQUEST, "validation_failed", "Input tidak valid", details, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(
            ConstraintViolationException ex,
            HttpServletRequest request
    ) {
        List<ApiErrorResponse.FieldErrorDetail> details = ex.getConstraintViolations()
                .stream()
                .map(this::toViolationDetail)
                .toList();
        return build(HttpStatus.BAD_REQUEST, "validation_failed", "Input tidak valid", details, request);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleHandlerMethodValidation(
            HandlerMethodValidationException ex,
            HttpServletRequest request
    ) {
        List<ApiErrorResponse.FieldErrorDetail> details = ex.getParameterValidationResults()
                .stream()
                .flatMap(result -> {
                    String paramName = result.getMethodParameter().getParameterName();
                    String field = paramName != null ? paramName : "parameter";
                    return result.getResolvableErrors().stream()
                            .map(err -> new ApiErrorResponse.FieldErrorDetail(
                                    field,
                                    err.getDefaultMessage() != null ? err.getDefaultMessage() : "tidak valid"
                            ));
                })
                .toList();
        return build(HttpStatus.BAD_REQUEST, "validation_failed", "Input tidak valid", details, request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingParam(
            MissingServletRequestParameterException ex,
            HttpServletRequest request
    ) {
        List<ApiErrorResponse.FieldErrorDetail> details = List.of(
                new ApiErrorResponse.FieldErrorDetail(ex.getParameterName(), "parameter wajib diisi")
        );
        return build(HttpStatus.BAD_REQUEST, "validation_failed", "Parameter request tidak lengkap", details, request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex,
            HttpServletRequest request
    ) {
        List<ApiErrorResponse.FieldErrorDetail> details = List.of(
                new ApiErrorResponse.FieldErrorDetail(ex.getName(), "format tipe nilai tidak sesuai")
        );
        return build(HttpStatus.BAD_REQUEST, "validation_failed", "Tipe parameter tidak valid", details, request);
    }

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ApiErrorResponse> handleBadRequest(
            BadRequestException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.BAD_REQUEST, ex.getCode(), ex.getMessage(), ex.getDetails(), request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableBody(
            HttpMessageNotReadableException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.BAD_REQUEST, "malformed_request", "Body request JSON tidak valid atau rusak", List.of(), request);
    }

    @ExceptionHandler(InvalidReorderException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidReorder(
            InvalidReorderException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.BAD_REQUEST, "invalid_reorder", ex.getMessage(), List.of(), request);
    }

    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ApiErrorResponse> handleUnauthorized(
            UnauthorizedException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.UNAUTHORIZED, "unauthorized", ex.getMessage(), List.of(), request);
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ApiErrorResponse> handleForbidden(
            ForbiddenException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.FORBIDDEN, "forbidden", ex.getMessage(), List.of(), request);
    }

    @ExceptionHandler({NotFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<ApiErrorResponse> handleNotFound(
            Exception ex,
            HttpServletRequest request
    ) {
        String message = ex instanceof NotFoundException ? ex.getMessage() : "Resource tidak ditemukan";
        return build(HttpStatus.NOT_FOUND, "not_found", message, List.of(), request);
    }

    @ExceptionHandler(SlugConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleSlugConflict(
            SlugConflictException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "slug_conflict", ex.getMessage(), List.of(), request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrity(
            DataIntegrityViolationException ex,
            HttpServletRequest request
    ) {
        log.warn("Data integrity violation on path={}: {}", request.getRequestURI(), ex.getMessage());
        return build(HttpStatus.CONFLICT, "conflict", "Data bertabrakan dengan constraint yang sudah ada", List.of(), request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(
            Exception ex,
            HttpServletRequest request
    ) {
        log.error("Unhandled exception on path={}", request.getRequestURI(), ex);
        return build(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "internal_error",
                "Terjadi kesalahan internal pada server",
                List.of(),
                request
        );
    }

    private ResponseEntity<ApiErrorResponse> build(
            HttpStatus status,
            String code,
            String message,
            List<ApiErrorResponse.FieldErrorDetail> details,
            HttpServletRequest request
    ) {
        ApiErrorResponse body = new ApiErrorResponse(
                status.value(),
                new ApiErrorResponse.ErrorBody(code, message, details),
                request.getRequestURI(),
                OffsetDateTime.now()
        );
        return ResponseEntity.status(status).body(body);
    }

    private ApiErrorResponse.FieldErrorDetail toFieldErrorDetail(FieldError fe) {
        return new ApiErrorResponse.FieldErrorDetail(
                fe.getField(),
                fe.getDefaultMessage() != null ? fe.getDefaultMessage() : "tidak valid"
        );
    }

    private ApiErrorResponse.FieldErrorDetail toViolationDetail(ConstraintViolation<?> violation) {
        String rawPath = violation.getPropertyPath() != null ? violation.getPropertyPath().toString() : "parameter";
        int lastDot = rawPath.lastIndexOf('.');
        String field = lastDot >= 0 && lastDot < rawPath.length() - 1 ? rawPath.substring(lastDot + 1) : rawPath;
        return new ApiErrorResponse.FieldErrorDetail(
                field,
                violation.getMessage() != null ? violation.getMessage() : "tidak valid"
        );
    }
}
