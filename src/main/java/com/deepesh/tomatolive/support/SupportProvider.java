package com.deepesh.tomatolive.support;

import com.deepesh.tomatolive.tracking.TrackingReader.Snapshot;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

@Component
public class SupportProvider {
    public record Evidence(Snapshot snapshot, String delayReason) {}
    public record Result(String focus, Evidence evidence) {}

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final ObjectMapper json;
    private final String endpoint;
    private final String model;
    private final String key;

    public SupportProvider(ObjectMapper json, @Value("${AI_CHAT_URL:}") String endpoint,
                           @Value("${AI_MODEL:}") String model, @Value("${AI_API_KEY:}") String key) {
        this.json = json;
        this.endpoint = endpoint;
        this.model = model;
        this.key = key;
    }

    // The application keeps precise location and rider identity in the customer response.
    private record ToolFacts(String orderId, String status, String paymentStatus,
                             boolean assigned, boolean freshLocation, Long pickupEtaSeconds,
                             Long deliveryEtaSeconds, List<String> history, String delayReason) {
        static ToolFacts from(Evidence evidence) {
            var s = evidence.snapshot();
            return new ToolFacts(s.orderId().toString(), s.status().name(), s.paymentStatus().name(),
                    s.riderId() != null, s.location() != null, s.pickupEtaSeconds(), s.deliveryEtaSeconds(),
                    s.history().stream().map(change -> change.status().name()).toList(), evidence.delayReason());
        }
    }

    Result ask(String question, Supplier<Evidence> tool) {
        if (key.isBlank() || model.isBlank() || endpoint.isBlank()) return null;
        try {
            var system = Map.of("role", "system", "content",
                    "Call get_order with no arguments. Then choose the most relevant answer focus based on the " +
                    "question and evidence. Reply with exactly TRACKING, DELAY or SUMMARY.");
            var user = Map.of("role", "user", "content", question);
            var definition = Map.of("type", "function", "function", Map.of("name", "get_order",
                    "description", "Read the authenticated customer's current order, payment, rider, ETA and delay signals.",
                    "parameters", Map.of("type", "object", "properties", Map.of(), "additionalProperties", false)));
            var reply = chat(Map.of("model", model, "messages", List.of(system, user),
                    "tools", List.of(definition), "tool_choice", "required"));
            var calls = reply.path("tool_calls");
            if (calls.size() != 1) return null;
            var call = calls.get(0);
            if (!"function".equals(call.path("type").asString()) || !call.path("id").isString()
                    || call.get("id").asString().isBlank()) return null;
            if (!"get_order".equals(call.path("function").path("name").asString())) return null;
            var args = json.readTree(call.path("function").path("arguments").asString());
            if (!args.isObject() || !args.isEmpty()) return null;
            Evidence evidence = tool.get();
            var output = Map.of("role", "tool", "tool_call_id", call.get("id").asString(),
                    "content", json.writeValueAsString(ToolFacts.from(evidence)));
            var focus = chat(Map.of("model", model, "messages", List.of(system, user, reply, output)))
                    .get("content").asString().trim();
            return Set.of("SUMMARY", "TRACKING", "DELAY").contains(focus) ? new Result(focus, evidence) : null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (com.deepesh.tomatolive.common.exception.ApiException denied) {
            throw denied;
        } catch (IOException | RuntimeException unavailable) {
            return null;
        }
    }

    private JsonNode chat(Map<String, Object> payload) throws IOException, InterruptedException {
        URI uri = URI.create(endpoint);
        if (!"https".equals(uri.getScheme()) && !"127.0.0.1".equals(uri.getHost()))
            throw new IOException("Remote AI requires HTTPS");
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(6))
                .header("Authorization", "Bearer " + key).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload))).build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IOException("AI unavailable");
        return json.readTree(response.body()).get("choices").get(0).get("message");
    }
}
