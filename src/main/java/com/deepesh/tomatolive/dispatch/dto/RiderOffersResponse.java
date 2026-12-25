package com.deepesh.tomatolive.dispatch.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record RiderOffersResponse(
        @JsonProperty("offers") List<OfferItem> offers
) {
    public record OfferItem(
            @JsonProperty("offer_id") String offerId,
            @JsonProperty("order_id") String orderId
    ) {
    }
}
