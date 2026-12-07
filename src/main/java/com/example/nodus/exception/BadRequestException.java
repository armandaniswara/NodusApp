package com.example.nodus.exception;

import java.util.List;

public class BadRequestException extends RuntimeException {

    private final String code;
    private final List<ApiErrorResponse.FieldErrorDetail> details;

    public BadRequestException(String message) {
        this("validation_failed", message, List.of());
    }

    public BadRequestException(String field, String fieldMessage, String message) {
        this("validation_failed", message, List.of(new ApiErrorResponse.FieldErrorDetail(field, fieldMessage)));
    }

    public BadRequestException(String code, String message, List<ApiErrorResponse.FieldErrorDetail> details) {
        super(message);
        this.code = code;
        this.details = details == null ? List.of() : details;
    }

    public String getCode() {
        return code;
    }

    public List<ApiErrorResponse.FieldErrorDetail> getDetails() {
        return details;
    }
}
