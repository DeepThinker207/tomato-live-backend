package com.deepesh.tomatolive.rider.controller;

import com.deepesh.tomatolive.rider.dto.RiderLocationRequest;
import com.deepesh.tomatolive.rider.dto.RiderLocationResponse;
import com.deepesh.tomatolive.rider.service.RiderLocationService;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import com.deepesh.tomatolive.security.AuthenticatedActorResolver;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/riders")
public class RiderLocationController {

    private final RiderLocationService riderLocationService;
    private final AuthenticatedActorResolver actorResolver;

    public RiderLocationController(RiderLocationService riderLocationService,
                                   AuthenticatedActorResolver actorResolver) {
        this.riderLocationService = riderLocationService;
        this.actorResolver = actorResolver;
    }

    @PostMapping("/{id}/location")
    public RiderLocationResponse updateLocation(@PathVariable UUID id,
                                                @Valid @RequestBody RiderLocationRequest request) {
        return riderLocationService.updateLocation(actorResolver.resolve(), id, request);
    }
}
