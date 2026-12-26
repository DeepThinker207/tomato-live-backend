package com.deepesh.tomatolive.tracking;

import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.security.AuthenticatedActor;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TrackingControllerTest {

    @Test
    void disconnectDuringRefreshRemovesClientWithoutCompletingWithError() throws Exception {
        TrackingReader reader = mock(TrackingReader.class);
        TrackingController controller = new TrackingController(null, reader);

        UUID orderId = UUID.randomUUID();
        AuthenticatedActor actor = new AuthenticatedActor(UUID.randomUUID(), com.deepesh.tomatolive.common.enums.Role.CUSTOMER);
        TrackingReader.Snapshot previous = snapshot(orderId, OrderStatus.READY, Instant.parse("2026-12-26T00:00:00Z"));
        TrackingReader.Snapshot current = snapshot(orderId, OrderStatus.READY, Instant.parse("2026-12-26T00:01:00Z"));

        when(reader.read(actor, orderId)).thenReturn(current);

        SseEmitter emitter = new SseEmitter(30_000L) {
            @Override
            public void send(SseEventBuilder builder) throws IOException {
                throw new AsyncRequestNotUsableException("broken pipe");
            }
        };

        Object sub = newSubscription(actor, previous, Instant.parse("2026-01-01T00:00:00Z"));

        @SuppressWarnings("unchecked")
        Map<SseEmitter, Object> clients = (Map<SseEmitter, Object>) ReflectionTestUtils.getField(controller, "clients");
        clients.put(emitter, sub);

        assertThatCode(controller::refresh).doesNotThrowAnyException();
        assertThat(clients).isEmpty();
    }

    @Test
    void unexpectedRefreshFailureRemovesClient() throws Exception {
        TrackingReader reader = mock(TrackingReader.class);
        TrackingController controller = new TrackingController(null, reader);

        UUID orderId = UUID.randomUUID();
        AuthenticatedActor actor = new AuthenticatedActor(UUID.randomUUID(), com.deepesh.tomatolive.common.enums.Role.CUSTOMER);
        TrackingReader.Snapshot previous = snapshot(orderId, OrderStatus.READY, Instant.parse("2026-12-26T00:00:00Z"));
        when(reader.read(actor, orderId)).thenThrow(new RuntimeException("boom"));

        SseEmitter emitter = new SseEmitter(30_000L);
        Object sub = newSubscription(actor, previous, Instant.parse("2026-01-01T00:00:00Z"));

        @SuppressWarnings("unchecked")
        Map<SseEmitter, Object> clients = (Map<SseEmitter, Object>) ReflectionTestUtils.getField(controller, "clients");
        clients.put(emitter, sub);

        assertThatCode(controller::refresh).doesNotThrowAnyException();
        assertThat(clients).isEmpty();
    }

    private Object newSubscription(AuthenticatedActor actor, TrackingReader.Snapshot snapshot, Instant sent) throws Exception {
        Class<?> type = Class.forName("com.deepesh.tomatolive.tracking.TrackingController$Subscription");
        var ctor = type.getDeclaredConstructor(AuthenticatedActor.class, TrackingReader.Snapshot.class, Instant.class);
        ctor.setAccessible(true);
        return ctor.newInstance(actor, snapshot, sent);
    }

    private TrackingReader.Snapshot snapshot(UUID orderId, OrderStatus status, Instant at) {
        return new TrackingReader.Snapshot(orderId, status, null, null, null, null, null,
                List.of(new TrackingReader.Change(status, at)));
    }
}
