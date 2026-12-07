package com.example.nodus.exception;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handlesDomainExceptionsWithExpectedStatusAndCode() {
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", "/books/10");

        ResponseEntity<ApiErrorResponse> badReq = handler.handleBadRequest(
                new BadRequestException("page", "minimal 1", "Input salah"), request
        );
        assertThat(badReq.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badReq.getBody().error().code()).isEqualTo("validation_failed");
        assertThat(badReq.getBody().error().details()).hasSize(1);
        assertThat(badReq.getBody().path()).isEqualTo("/books/10");

        ResponseEntity<ApiErrorResponse> reorder = handler.handleInvalidReorder(
                new InvalidReorderException("duplikat"), request
        );
        assertThat(reorder.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(reorder.getBody().error().code()).isEqualTo("invalid_reorder");

        ResponseEntity<ApiErrorResponse> unauthorized = handler.handleUnauthorized(
                new UnauthorizedException("belum login"), request
        );
        assertThat(unauthorized.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(unauthorized.getBody().error().code()).isEqualTo("unauthorized");

        ResponseEntity<ApiErrorResponse> forbidden = handler.handleForbidden(
                new ForbiddenException("bukan pemilik"), request
        );
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(forbidden.getBody().error().code()).isEqualTo("forbidden");

        ResponseEntity<ApiErrorResponse> notFound = handler.handleNotFound(
                new NotFoundException("tidak ada"), request
        );
        assertThat(notFound.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(notFound.getBody().error().message()).isEqualTo("tidak ada");

        ResponseEntity<ApiErrorResponse> missingStatic = handler.handleNotFound(
                mock(NoResourceFoundException.class), request
        );
        assertThat(missingStatic.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(missingStatic.getBody().error().message()).isEqualTo("Resource tidak ditemukan");

        ResponseEntity<ApiErrorResponse> slugConflict = handler.handleSlugConflict(
                new SlugConflictException("slug dipakai"), request
        );
        assertThat(slugConflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(slugConflict.getBody().error().code()).isEqualTo("slug_conflict");

        ResponseEntity<ApiErrorResponse> dbConflict = handler.handleDataIntegrity(
                new DataIntegrityViolationException("unique violation"), request
        );
        assertThat(dbConflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(dbConflict.getBody().error().code()).isEqualTo("conflict");

        ResponseEntity<ApiErrorResponse> unexpected = handler.handleUnexpected(
                new RuntimeException("boom"), request
        );
        assertThat(unexpected.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(unexpected.getBody().error().code()).isEqualTo("internal_error");
    }

    @Test
    void handlesSpringValidationAndRequestBindingExceptions() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/books");

        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "book");
        bindingResult.addError(new FieldError("book", "title", "wajib diisi"));
        MethodArgumentNotValidException methodArgEx = mock(MethodArgumentNotValidException.class);
        when(methodArgEx.getBindingResult()).thenReturn(bindingResult);

        ResponseEntity<ApiErrorResponse> validationResp = handler.handleMethodArgumentNotValid(methodArgEx, request);
        assertThat(validationResp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(validationResp.getBody().error().details())
                .extracting(ApiErrorResponse.FieldErrorDetail::field, ApiErrorResponse.FieldErrorDetail::message)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("title", "wajib diisi"));

        @SuppressWarnings("unchecked")
        ConstraintViolation<Object> violation = mock(ConstraintViolation.class);
        Path path = mock(Path.class);
        when(path.toString()).thenReturn("search.q");
        when(violation.getPropertyPath()).thenReturn(path);
        when(violation.getMessage()).thenReturn("minimal 2 karakter");

        ResponseEntity<ApiErrorResponse> constraintResp = handler.handleConstraintViolation(
                new ConstraintViolationException(Set.of(violation)), request
        );
        assertThat(constraintResp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(constraintResp.getBody().error().details().getFirst().field()).isEqualTo("q");

        ResponseEntity<ApiErrorResponse> missingParam = handler.handleMissingParam(
                new MissingServletRequestParameterException("q", "String"), request
        );
        assertThat(missingParam.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(missingParam.getBody().error().details().getFirst().field()).isEqualTo("q");

        MethodArgumentTypeMismatchException mismatchEx = mock(MethodArgumentTypeMismatchException.class);
        when(mismatchEx.getName()).thenReturn("bookId");
        ResponseEntity<ApiErrorResponse> mismatchResp = handler.handleTypeMismatch(mismatchEx, request);
        assertThat(mismatchResp.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(mismatchResp.getBody().error().details().getFirst().field()).isEqualTo("bookId");

        ResponseEntity<ApiErrorResponse> malformed = handler.handleUnreadableBody(
                new HttpMessageNotReadableException("broken json", new MockHttpInputMessage(new byte[0])), request
        );
        assertThat(malformed.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(malformed.getBody().error().code()).isEqualTo("malformed_request");
    }
}
