package com.novisvet.kolbidjon;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;

/** OpenAI-compatible text transport. It never interprets a reply as a game action. */
final class NpcDialogueTransport {
    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private static final int BODY_LIMIT = 128 * 1024;
    private static final String DEFAULT_ENDPOINT = "https://opencode.ai/zen/go/v1/chat/completions";

    enum Status { OK, HTTP, EMPTY, INVALID_SETTINGS, UNAVAILABLE }
    record Result(Status status, int httpStatus, String text) {}
    record Turn(String role, String content) {}

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    CompletableFuture<Result> ask(String endpoint, String key, int timeout, String model,
            String system, List<Turn> history, String question, int maxTokens) {
        try {
            int seconds = Math.clamp(timeout, 2, 45);
            var request = HttpRequest.newBuilder(endpoint(endpoint))
                    .timeout(Duration.ofSeconds(seconds))
                    .header("Authorization", "Bearer " + key)
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .header("x-opencode-session", "kolbidjon-" + UUID.randomUUID())
                    .header("User-Agent", "KolbidjonPlugin/4.0")
                    .POST(HttpRequest.BodyPublishers.ofString(payload(model, system, history, question, maxTokens),
                            StandardCharsets.UTF_8))
                    .build();
            var sent = http.sendAsync(request, ignored -> new LimitedBody());
            return sent.copy().orTimeout(seconds, TimeUnit.SECONDS).handle((response, failure) -> {
                if (failure != null) {
                    sent.cancel(true);
                    return new Result(Status.UNAVAILABLE, 0, null);
                }
                int status = response.statusCode();
                if (status < 200 || status >= 300) return new Result(Status.HTTP, status, null);
                String answer = content(response.body());
                return answer == null ? new Result(Status.EMPTY, status, null) : new Result(Status.OK, status, answer);
            });
        } catch (IllegalArgumentException ex) {
            return CompletableFuture.completedFuture(new Result(Status.INVALID_SETTINGS, 0, null));
        } catch (RuntimeException ex) {
            return CompletableFuture.completedFuture(new Result(Status.UNAVAILABLE, 0, null));
        }
    }

    static URI endpoint(String raw) {
        URI uri = URI.create(raw == null ? DEFAULT_ENDPOINT : raw);
        var host = uri.getHost();
        if (host == null || uri.getRawUserInfo() != null || uri.getRawFragment() != null)
            throw new IllegalArgumentException("Invalid AI endpoint");
        if ("https".equalsIgnoreCase(uri.getScheme())) return uri;
        String address = host.toLowerCase(Locale.ROOT);
        if ("http".equalsIgnoreCase(uri.getScheme())
                && (address.equals("127.0.0.1") || address.equals("[::1]") || address.equals("localhost"))) return uri;
        throw new IllegalArgumentException("AI endpoint requires HTTPS or local testing");
    }

    private static String payload(String model, String system, List<Turn> history, String question, int maxTokens) {
        var request = new JsonObject();
        request.addProperty("model", model);
        request.addProperty("stream", false);
        request.addProperty("reasoning_effort", "none");
        request.addProperty("temperature", 0.75);
        request.addProperty("max_tokens", Math.clamp(maxTokens, 120, 500));
        var messages = new JsonArray();
        messages.add(turn("system", system));
        history.forEach(t -> messages.add(turn(t.role(), t.content())));
        messages.add(turn("user", question));
        request.add("messages", messages);
        return JSON.toJson(request);
    }

    private static JsonObject turn(String role, String contents) {
        var turn = new JsonObject();
        turn.addProperty("role", role);
        turn.addProperty("content", contents);
        return turn;
    }

    static String content(String body) {
        try {
            JsonElement root = JSON.fromJson(body, JsonElement.class);
            if (root == null || !root.isJsonObject()) return null;
            var choices = root.getAsJsonObject().get("choices");
            if (choices == null || !choices.isJsonArray() || choices.getAsJsonArray().isEmpty()) return null;
            var choice = choices.getAsJsonArray().get(0);
            if (!choice.isJsonObject()) return null;
            var message = choice.getAsJsonObject().get("message");
            if (message == null || !message.isJsonObject()) return null;
            var content = message.getAsJsonObject().get("content");
            if (content == null || !content.isJsonPrimitive() || !content.getAsJsonPrimitive().isString()) return null;
            String answer = NpcDialogueText.clean(content.getAsString());
            return answer.isEmpty() ? null : answer;
        } catch (JsonParseException ignored) {
            return null;
        }
    }

    /** Stops receiving oversized responses instead of retaining arbitrary provider bodies. */
    private static final class LimitedBody implements HttpResponse.BodySubscriber<String> {
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private final CompletableFuture<String> result = new CompletableFuture<>();
        private Flow.Subscription subscription;

        @Override public CompletionStage<String> getBody() { return result; }
        @Override public void onSubscribe(Flow.Subscription value) {
            subscription = value;
            value.request(1);
        }
        @Override public void onNext(List<ByteBuffer> buffers) {
            for (var buffer : buffers) {
                if (buffer.remaining() > BODY_LIMIT - bytes.size()) {
                    subscription.cancel();
                    result.completeExceptionally(new IOException("AI response too large"));
                    return;
                }
                var chunk = new byte[buffer.remaining()];
                buffer.get(chunk);
                bytes.writeBytes(chunk);
            }
            subscription.request(1);
        }
        @Override public void onError(Throwable error) { result.completeExceptionally(error); }
        @Override public void onComplete() { result.complete(bytes.toString(StandardCharsets.UTF_8)); }
    }
}
