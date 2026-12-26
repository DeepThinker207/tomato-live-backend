package com.deepesh.tomatolive.tracking;

import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import com.deepesh.tomatolive.security.AuthenticatedActorResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@RestController
public class TrackingController {
    private static final Logger log = LoggerFactory.getLogger(TrackingController.class);
    private record Subscription(AuthenticatedActor actor, TrackingReader.Snapshot last, Instant sent) {}
    private final ConcurrentHashMap<SseEmitter, Subscription> clients = new ConcurrentHashMap<>();
    private final AuthenticatedActorResolver actors;
    private final TrackingReader reader;

    public TrackingController(AuthenticatedActorResolver actors, TrackingReader reader) {
        this.actors = actors;
        this.reader = reader;
    }

    @GetMapping(value = "/api/orders/{id}/track", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter open(@PathVariable UUID id) throws IOException {
        var actor = actors.resolve();
        var snapshot = reader.read(actor, id);
        var emitter = new SseEmitter(300_000L);
        emitter.onCompletion(() -> clients.remove(emitter));
        emitter.onTimeout(() -> {
            clients.remove(emitter);
            emitter.complete();
        });
        emitter.onError(error -> clients.remove(emitter));
        emitter.send(SseEmitter.event().name("snapshot").data(snapshot));
        if (terminal(snapshot)) emitter.complete();
        else clients.put(emitter, new Subscription(actor, snapshot, Instant.now()));
        return emitter;
    }

    private boolean terminal(TrackingReader.Snapshot data) {
        return data.status() == OrderStatus.DELIVERED || data.status() == OrderStatus.CANCELLED;
    }

    @Scheduled(fixedDelay = 1000)
    public synchronized void refresh() {
        clients.forEach((emitter, sub) -> {
            try {
                var previous = sub.last();
                var current = reader.read(sub.actor(), previous.orderId());
                if (!current.equals(previous)) {
                    for (var change : current.history().subList(previous.history().size(), current.history().size())) {
                        emitter.send(SseEmitter.event().name("status").data(change));
                    }
                    emitter.send(SseEmitter.event().name("snapshot").data(current));
                } else if (sub.sent().plusSeconds(15).isBefore(Instant.now())) {
                    emitter.send(SseEmitter.event().comment("heartbeat"));
                } else return;
                if (terminal(current)) {
                    clients.remove(emitter);
                    emitter.complete();
                } else clients.replace(emitter, sub, new Subscription(sub.actor(), current, Instant.now()));
            } catch (Exception error) {
                clients.remove(emitter);
                if (isDisconnect(error)) {
                    try {
                        emitter.complete();
                    } catch (RuntimeException ignored) {
                        // The client is already gone.
                    }
                    return;
                }
                log.error("Unexpected tracking refresh failure for order {}", sub.last().orderId(), error);
                try {
                    emitter.complete();
                } catch (RuntimeException ignored) {
                    // Avoid a second async error dispatch on a broken stream.
                }
            }
        });
    }

    private boolean isDisconnect(Throwable error) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current instanceof AsyncRequestNotUsableException || current instanceof IOException) {
                return true;
            }
            String name = current.getClass().getSimpleName();
            if ("ClientAbortException".equals(name)) {
                return true;
            }
        }
        return false;
    }
}
