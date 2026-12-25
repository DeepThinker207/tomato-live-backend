package com.deepesh.tomatolive.common.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required."),
    FORBIDDEN_ROLE(HttpStatus.FORBIDDEN, "FORBIDDEN_ROLE", "Your role is not allowed to perform this operation."),
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "The request contains invalid fields."),
    BAD_REQUEST(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "The request is invalid."),
    CUSTOMER_NOT_FOUND(HttpStatus.UNAUTHORIZED, "CUSTOMER_NOT_FOUND", "Authenticated customer account was not found."),
    RESTAURANT_NOT_FOUND(HttpStatus.NOT_FOUND, "RESTAURANT_NOT_FOUND", "Restaurant was not found."),
    RESTAURANT_INACTIVE(HttpStatus.CONFLICT, "RESTAURANT_INACTIVE", "Restaurant is not currently accepting orders."),
    IDEMPOTENCY_KEY_CONFLICT(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_CONFLICT",
            "This idempotency key was already used with a different request."),
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order was not found."),
    INVALID_ORDER_TRANSITION(HttpStatus.CONFLICT, "INVALID_ORDER_TRANSITION",
            "This order cannot be moved to the requested status."),
    PAYMENT_NOT_COMPLETED(HttpStatus.CONFLICT, "PAYMENT_NOT_COMPLETED",
            "Order cannot be placed before payment succeeds."),
    CANCELLATION_REASON_REQUIRED(HttpStatus.BAD_REQUEST, "CANCELLATION_REASON_REQUIRED",
            "A cancellation reason is required."),
    RIDER_NOT_FOUND(HttpStatus.NOT_FOUND, "RIDER_NOT_FOUND", "Rider was not found."),
    RIDER_ACCESS_DENIED(HttpStatus.FORBIDDEN, "RIDER_ACCESS_DENIED",
            "A rider can only update their own location."),
    OFFER_NOT_FOUND(HttpStatus.NOT_FOUND, "OFFER_NOT_FOUND", "Rider offer was not found."),
    OFFER_ACCESS_DENIED(HttpStatus.FORBIDDEN, "OFFER_ACCESS_DENIED",
            "This offer does not belong to the authenticated rider."),
    OFFER_NOT_PENDING(HttpStatus.CONFLICT, "OFFER_NOT_PENDING", "This offer is no longer pending."),
    OFFER_EXPIRED(HttpStatus.CONFLICT, "OFFER_EXPIRED", "This offer has expired."),
    ORDER_ALREADY_ASSIGNED(HttpStatus.CONFLICT, "ORDER_ALREADY_ASSIGNED",
            "This order has already been assigned to a rider."),
    PAYMENT_WEBHOOK_SIGNATURE_INVALID(HttpStatus.UNAUTHORIZED, "PAYMENT_WEBHOOK_SIGNATURE_INVALID",
            "Payment webhook signature is missing or invalid."),
    PAYMENT_WEBHOOK_TIMESTAMP_INVALID(HttpStatus.UNAUTHORIZED, "PAYMENT_WEBHOOK_TIMESTAMP_INVALID",
            "Payment webhook timestamp is missing, invalid, or outside tolerance."),
    PAYMENT_WEBHOOK_INVALID_PAYLOAD(HttpStatus.BAD_REQUEST, "PAYMENT_WEBHOOK_INVALID_PAYLOAD",
            "Payment webhook payload is invalid."),
    PAYMENT_WEBHOOK_AMOUNT_MISMATCH(HttpStatus.CONFLICT, "PAYMENT_WEBHOOK_AMOUNT_MISMATCH",
            "Payment webhook amount does not match the order total."),
    PAYMENT_WEBHOOK_EVENT_CONFLICT(HttpStatus.CONFLICT, "PAYMENT_WEBHOOK_EVENT_CONFLICT",
            "Payment webhook event ID was already used with a different payload."),
    CONFLICT(HttpStatus.CONFLICT, "CONFLICT", "The request conflicts with the current state."),
    EVAL_DISABLED(HttpStatus.FORBIDDEN, "EVAL_DISABLED", "Evaluation endpoints are disabled."),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "An unexpected error occurred.");

    private final HttpStatus status;
    private final String code;
    private final String message;

    ErrorCode(HttpStatus status, String code, String message) {
        this.status = status;
        this.code = code;
        this.message = message;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
