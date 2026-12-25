package com.deepesh.tomatolive.support;

import com.deepesh.tomatolive.order.enums.OrderStatus;
import com.deepesh.tomatolive.order.enums.PaymentStatus;
import com.deepesh.tomatolive.tracking.TrackingReader.Snapshot;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class SupportProviderTest {
    @Test
    void missingKeyAndTimeoutDoNotRunTool() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var requests = new AtomicInteger();
        server.createContext("/", exchange -> {
            requests.incrementAndGet();
            // Leave the connection open without headers until the request times out.
        });
        server.start();
        try {
            var url = "http://127.0.0.1:" + server.getAddress().getPort();
            var missing = new SupportProvider(new ObjectMapper(), url, "mock", "");
            assertThat(missing.ask("where", () -> { throw new AssertionError(); })).isNull();
            var slow = new SupportProvider(new ObjectMapper(), url, "mock", UUID.randomUUID().toString());
            org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(10),
                    () -> { assertThat(slow.ask("where", () -> { throw new AssertionError(); })).isNull(); });
            assertThat(requests.get()).isOne();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void executesOnlyScopedToolAndReturnsEvidenceToModel() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var calls = new AtomicInteger();
        var second = new AtomicReference<String>();
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            int n = calls.incrementAndGet();
            if (n == 2) second.set(body);
            String reply = switch (n) {
                case 1 -> """
                    {"choices":[{"message":{"role":"assistant","tool_calls":[{"id":"abc","type":"function",
                    "function":{"name":"get_order","arguments":"{}"}}]}}]}
                    """;
                case 2 -> """
                    {"choices":[{"message":{"content":"DELAY"}}]}
                    """;
                case 4 -> """
                    {"choices":[{"message":{"tool_calls":[{"id":"x","type":"function",
                    "function":{"name":"get_order","arguments":"{\\"id\\":1}"}}]}}]}
                    """;
                case 5 -> """
                    {"choices":[{"message":{"tool_calls":[{"id":"x","type":"function",
                    "function":{"name":"get_order","arguments":"{}"}}]}}]}
                    """;
                case 6 -> """
                    {"choices":[{"message":{"content":"DELIVERED"}}]}
                    """;
                default -> """
                    {"choices":[{"message":{"tool_calls":[{"function":{"name":"arbitrary_sql"}}]}}]}
                    """;
            };
            byte[] bytes = reply.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try {
            var provider = new SupportProvider(new ObjectMapper(), "http://127.0.0.1:" + server.getAddress().getPort(),
                    "mock", UUID.randomUUID().toString());
            var snapshot = new Snapshot(UUID.randomUUID(), OrderStatus.READY, PaymentStatus.SUCCEEDED,
                    null, null, null, null, List.of());
            var result = provider.ask("Why late?", () -> new SupportProvider.Evidence(snapshot, "NO_RIDER_AVAILABLE"));
            assertThat(result.focus()).isEqualTo("DELAY");
            assertThat(second.get()).contains("tool_call_id", "abc", snapshot.orderId().toString(),
                    "READY", "SUCCEEDED", "NO_RIDER_AVAILABLE");
            assertThat(provider.ask("inject", () -> { throw new AssertionError(); })).isNull();
            assertThat(provider.ask("override", () -> { throw new AssertionError(); })).isNull();
            assertThat(provider.ask("invent", () -> new SupportProvider.Evidence(snapshot, "UNKNOWN"))).isNull();
            assertThat(calls.get()).isEqualTo(6);
        } finally {
            server.stop(0);
        }
    }
}
