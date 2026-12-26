package com.deepesh.tomatolive.common.exception;

import com.deepesh.tomatolive.common.response.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.io.IOException;

import java.time.Instant;
import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiErrorResponse> handleApiException(ApiException ex, HttpServletRequest request) {
        ErrorCode errorCode = ex.getErrorCode();
        return build(errorCode.getStatus(), errorCode, errorCode.getMessage(), request, List.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(MethodArgumentNotValidException ex,
                                                             HttpServletRequest request) {
        List<ApiErrorResponse.FieldError> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new ApiErrorResponse.FieldError(error.getField(), error.getDefaultMessage()))
                .toList();
        return build(ErrorCode.VALIDATION_ERROR.getStatus(), ErrorCode.VALIDATION_ERROR,
                ErrorCode.VALIDATION_ERROR.getMessage(), request, fieldErrors);
    }

    @ExceptionHandler({ConstraintViolationException.class, MissingRequestHeaderException.class,
            MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ApiErrorResponse> handleBadRequest(Exception ex, HttpServletRequest request) {
        return build(ErrorCode.BAD_REQUEST.getStatus(), ErrorCode.BAD_REQUEST,
                ErrorCode.BAD_REQUEST.getMessage(), request, List.of());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex,
                                                                HttpServletRequest request) {
        log.warn("Database constraint violation during {}", request.getMethod());
        return build(ErrorCode.CONFLICT.getStatus(), ErrorCode.CONFLICT,
                ErrorCode.CONFLICT.getMessage(), request, List.of());
    }

    @ExceptionHandler({AsyncRequestNotUsableException.class, AsyncRequestTimeoutException.class})
    public ResponseEntity<Void> handleAsyncLifecycle(Exception ex, HttpServletRequest request) {
        if (isEventStream(request) || request.isAsyncStarted() || responseCommitted(request)) {
            return null;
        }
        return ResponseEntity.status(ErrorCode.INTERNAL_ERROR.getStatus()).build();
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) throws Exception {
        if (isDisconnect(ex)) {
            if (isEventStream(request) || request.isAsyncStarted() || responseCommitted(request)) {
                return null;
            }
        }
        if (isEventStream(request) || responseCommitted(request)) {
            if (ex instanceof IOException io) {
                throw io;
            }
            throw ex;
        }
        log.error("Unexpected {} during {}", ex.getClass().getSimpleName(), request.getMethod());
        return build(ErrorCode.INTERNAL_ERROR.getStatus(), ErrorCode.INTERNAL_ERROR,
                ErrorCode.INTERNAL_ERROR.getMessage(), request, List.of());
    }

    private boolean isDisconnect(Throwable error) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current instanceof AsyncRequestNotUsableException || current instanceof IOException) {
                return true;
            }
            if ("ClientAbortException".equals(current.getClass().getSimpleName())) {
                return true;
            }
        }
        return false;
    }

    private boolean isEventStream(HttpServletRequest request) {
        String accept = request.getHeader("Accept");
        return accept != null && accept.contains(MediaType.TEXT_EVENT_STREAM_VALUE);
    }

    private boolean responseCommitted(HttpServletRequest request) {
        Object response = request.getAttribute("jakarta.servlet.http.HttpServletResponse");
        if (response instanceof jakarta.servlet.http.HttpServletResponse httpResponse) {
            return httpResponse.isCommitted();
        }
        return false;
    }

    private ResponseEntity<ApiErrorResponse> build(HttpStatus status, ErrorCode errorCode, String message,
                                                   HttpServletRequest request,
                                                   List<ApiErrorResponse.FieldError> fieldErrors) {
        ApiErrorResponse body = new ApiErrorResponse(
                Instant.now(),
                status.value(),
                status.getReasonPhrase(),
                errorCode.getCode(),
                message,
                request.getRequestURI(),
                fieldErrors
        );
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
    }
}
