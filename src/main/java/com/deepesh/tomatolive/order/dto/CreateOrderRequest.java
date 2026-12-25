package com.deepesh.tomatolive.order.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.math.BigDecimal;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record CreateOrderRequest(
        @NotNull UUID restaurantId,
        @NotEmpty @Size(max = 50) List<@NotNull @Valid CreateOrderItemRequest> items,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Min(-90) @Max(90) BigDecimal deliveryLatitude,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Min(-180) @Max(180) BigDecimal deliveryLongitude
) {
    public CreateOrderRequest(UUID restaurantId, List<CreateOrderItemRequest> items) {
        this(restaurantId, items, null, null);
    }

    @AssertTrue(message = "Supply both delivery coordinates or neither")
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isDestinationComplete() {
        return (deliveryLatitude == null) == (deliveryLongitude == null);
    }
}
