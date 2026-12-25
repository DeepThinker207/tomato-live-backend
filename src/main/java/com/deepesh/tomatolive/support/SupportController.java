package com.deepesh.tomatolive.support;

import com.deepesh.tomatolive.dispatch.enums.RiderOfferStatus;
import com.deepesh.tomatolive.dispatch.repository.DispatchJobRepository;
import com.deepesh.tomatolive.dispatch.repository.RiderOfferRepository;
import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.security.AuthenticatedActorResolver;
import com.deepesh.tomatolive.tracking.TrackingReader;
import com.deepesh.tomatolive.tracking.TrackingReader.Snapshot;
import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@RestController
public class SupportController {
    public record Question(@JsonAlias("order_id") @NotNull UUID orderId,
                           @JsonAlias("message") @NotBlank @Size(max = 500) String question) {}
    public record Answer(String source, String answer, String delayReason, Snapshot facts) {}

    private final TrackingReader reader;
    private final AuthenticatedActorResolver actors;
    private final DispatchJobRepository jobs;
    private final RiderOfferRepository offers;
    private final SupportProvider provider;

    public SupportController(TrackingReader reader, AuthenticatedActorResolver actors,
                             DispatchJobRepository jobs, RiderOfferRepository offers, SupportProvider provider) {
        this.reader = reader;
        this.actors = actors;
        this.jobs = jobs;
        this.offers = offers;
        this.provider = provider;
    }

    @PostMapping("/api/support/ask")
    public Answer ask(@Valid @RequestBody Question request) {
        var actor = actors.resolve();
        var initial = reader.read(actor, request.orderId());
        var result = provider.ask(request.question(), () -> {
            var current = reader.read(actor, request.orderId());
            return new SupportProvider.Evidence(current, classify(current));
        });
        if (result != null) return render("AI_TOOL", result.focus(), result.evidence());
        return render("FALLBACK", "SUMMARY", new SupportProvider.Evidence(initial, classify(initial)));
    }

    private String classify(Snapshot s) {
        if (s.riderId() != null && s.location() == null) return "LOCATION_UPDATE_MISSING";
        if (s.status() == OrderStatus.READY && s.riderId() == null) {
            if (!offers.findByOrder_IdAndStatus(s.orderId(), RiderOfferStatus.EXPIRED).isEmpty())
                return "DISPATCH_TIMEOUT";
            if (jobs.findByOrder_Id(s.orderId()).map(j -> "No eligible rider available".equals(j.getLastError()))
                    .orElse(false)) return "NO_RIDER_AVAILABLE";
        }
        if (s.status() == OrderStatus.ACCEPTED && !s.history().isEmpty()
                && s.history().getLast().at().isBefore(Instant.now().minusSeconds(1200)))
            return "RESTAURANT_PREPARATION_DELAY";
        return switch (s.status()) {
            case PAYMENT_PENDING -> "PAYMENT_PENDING";
            case ACCEPTED -> "RESTAURANT_PREPARATION";
            case PICKED_UP -> "DELIVERY_IN_PROGRESS";
            default -> "UNKNOWN";
        };
    }

    private Answer render(String source, String focus, SupportProvider.Evidence evidence) {
        var s = evidence.snapshot();
        String status = "Order " + s.status() + ". Payment " + s.paymentStatus() + ".";
        String tracking = (s.riderId() == null ? "No active rider." : "Rider assigned.")
                + (s.pickupEtaSeconds() == null ? " Pickup ETA unavailable." :
                " Estimated pickup in " + s.pickupEtaSeconds() + " seconds.") + (s.deliveryEtaSeconds() == null
                ? " Delivery ETA unavailable." : " Estimated delivery in " + s.deliveryEtaSeconds() + " seconds.");
        String delay = switch (evidence.delayReason()) {
            case "PAYMENT_PENDING" -> "Waiting for payment confirmation.";
            case "RESTAURANT_PREPARATION" -> "The restaurant has accepted the order and has not marked it ready.";
            case "RESTAURANT_PREPARATION_DELAY" -> "The order has been in preparation for over 20 minutes.";
            case "DELIVERY_IN_PROGRESS" -> "The rider has picked up the order.";
            case "LOCATION_UPDATE_MISSING" -> "There is no recent rider location update.";
            case "DISPATCH_TIMEOUT" -> "A rider offer expired without acceptance.";
            case "NO_RIDER_AVAILABLE" -> "The last search found no eligible rider.";
            default -> "No confirmed delay reason is available.";
        };
        String answer = switch (focus) {
            case "TRACKING" -> tracking + " " + status;
            case "DELAY" -> delay + " " + status + " " + tracking;
            default -> status + " " + tracking + " " + delay;
        };
        return new Answer(source, answer, evidence.delayReason(), s);
    }
}
