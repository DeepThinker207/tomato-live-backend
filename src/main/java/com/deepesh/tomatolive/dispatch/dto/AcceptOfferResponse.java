package com.deepesh.tomatolive.dispatch.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record AcceptOfferResponse(
        @JsonProperty("offer_id") String offerId,
        @JsonProperty("order_id") String orderId,
        @JsonProperty("rider_id") String riderId,
        @JsonProperty("status") String status
) {
}
