package com.deepesh.tomatolive.rider.service;

import com.deepesh.tomatolive.common.enums.Role;
import com.deepesh.tomatolive.common.exception.ApiException;
import com.deepesh.tomatolive.common.exception.ErrorCode;
import com.deepesh.tomatolive.rider.dto.RiderLocationRequest;
import com.deepesh.tomatolive.rider.dto.RiderLocationResponse;
import com.deepesh.tomatolive.rider.entity.RiderLocation;
import com.deepesh.tomatolive.rider.location.RiderLocationStore;
import com.deepesh.tomatolive.rider.repository.RiderLocationRepository;
import com.deepesh.tomatolive.rider.repository.RiderProfileRepository;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

@Service
public class RiderLocationService {

    private final RiderProfileRepository riderProfileRepository;
    private final RiderLocationRepository riderLocationRepository;
    private final RiderLocationStore riderLocationStore;

    public RiderLocationService(RiderProfileRepository riderProfileRepository,
                                RiderLocationRepository riderLocationRepository,
                                RiderLocationStore riderLocationStore) {
        this.riderProfileRepository = riderProfileRepository;
        this.riderLocationRepository = riderLocationRepository;
        this.riderLocationStore = riderLocationStore;
    }

    @Transactional
    public RiderLocationResponse updateLocation(AuthenticatedActor actor,
                                                UUID riderId,
                                                RiderLocationRequest request) {
        if (actor.role() != Role.RIDER) {
            throw new ApiException(ErrorCode.FORBIDDEN_ROLE);
        }
        if (!actor.userId().equals(riderId)) {
            throw new ApiException(ErrorCode.RIDER_ACCESS_DENIED);
        }
        if (!riderProfileRepository.existsById(riderId)) {
            throw new ApiException(ErrorCode.RIDER_NOT_FOUND);
        }

        BigDecimal latitude = request.latitude().setScale(6, RoundingMode.HALF_UP);
        BigDecimal longitude = request.longitude().setScale(6, RoundingMode.HALF_UP);
        Instant recordedAt = Instant.now();

        RiderLocation location = riderLocationRepository.findById(riderId).orElse(null);
        if (location == null) {
            riderLocationRepository.save(new RiderLocation(riderId, latitude, longitude, recordedAt));
        } else if (!location.getRecordedAt().plusSeconds(60).isAfter(recordedAt)) {
            // Redis serves live reads. PostgreSQL only needs a periodic checkpoint.
            location.update(latitude, longitude, recordedAt);
            riderLocationRepository.save(location);
        }

        riderLocationStore.update(riderId, latitude, longitude, recordedAt);
        return new RiderLocationResponse(riderId.toString(), latitude, longitude, recordedAt);
    }
}
