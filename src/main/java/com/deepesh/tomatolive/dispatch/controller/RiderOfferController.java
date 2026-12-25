package com.deepesh.tomatolive.dispatch.controller;

import com.deepesh.tomatolive.dispatch.dto.AcceptOfferResponse;
import com.deepesh.tomatolive.dispatch.dto.RiderOffersResponse;
import com.deepesh.tomatolive.dispatch.service.RiderOfferService;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import com.deepesh.tomatolive.security.AuthenticatedActorResolver;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/riders")
public class RiderOfferController {

    private final RiderOfferService riderOfferService;
    private final AuthenticatedActorResolver actorResolver;

    public RiderOfferController(RiderOfferService riderOfferService,
                                AuthenticatedActorResolver actorResolver) {
        this.riderOfferService = riderOfferService;
        this.actorResolver = actorResolver;
    }

    @GetMapping("/{id}/offers")
    public RiderOffersResponse getOffers(@PathVariable UUID id) {
        return riderOfferService.getOffers(actorResolver.resolve(), id);
    }

    @PostMapping("/{id}/offers/{offerId}/accept")
    public AcceptOfferResponse acceptOffer(@PathVariable UUID id,
                                           @PathVariable UUID offerId) {
        return riderOfferService.acceptOffer(actorResolver.resolve(), id, offerId);
    }
}
