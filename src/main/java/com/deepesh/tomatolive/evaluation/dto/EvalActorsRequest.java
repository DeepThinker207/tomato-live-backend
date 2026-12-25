package com.deepesh.tomatolive.evaluation.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = false)
public record EvalActorsRequest(
        @NotNull @Min(0) @Max(200) Integer riders,
        @NotNull @Min(0) @Max(200) Integer restaurants,
        @NotNull @Min(0) @Max(200) Integer customers,
        @NotNull @Valid NearCoordinates near,
        @JsonProperty("rider_capacity") @NotNull @Min(1) @Max(20) Integer riderCapacity
) {

    @JsonAnySetter
    public void rejectUnknownField(String key, Object value) {
        throw new IllegalArgumentException("Unknown field: " + key);
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record NearCoordinates(
            @NotNull @DecimalMin("-85.051128") @DecimalMax("85.051128") BigDecimal lat,
            @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") BigDecimal lng
    ) {

        @JsonAnySetter
        public void rejectUnknownField(String key, Object value) {
            throw new IllegalArgumentException("Unknown field: " + key);
        }
    }
}
