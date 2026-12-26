package dev.skypocket.update;

import java.io.IOException;
import java.io.InputStream;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.TimeUnit;

/** Worker-only transport. Until deployment there is no production endpoint. */
public final class ManifestSource implements UpdateSource {
    private final URI uri;

    public ManifestSource(int localPort) {
        if (localPort < 1 || localPort > 65535) throw new IllegalArgumentException("Invalid local port");
        uri = URI.create("http://127.0.0.1:" + localPort + "/updates.json");
    }

    @Override public Response fetch(String etag, Clock clock) throws Exception {
        var request = HttpRequest.newBuilder(uri).timeout(UpdatePolicy.HTTP_TIMEOUT).header("Accept", "application/json");
        if (etag != null) request.header("If-None-Match", etag);
        var client = HttpClient.newBuilder().connectTimeout(UpdatePolicy.HTTP_TIMEOUT).proxy(ProxySelector.of(null))
                .followRedirects(HttpClient.Redirect.NEVER).version(HttpClient.Version.HTTP_1_1).build();
        try {
            var pending = client.sendAsync(request.build(), ManifestSource::bodyHandler);
            HttpResponse<Payload> response;
            try {
                response = pending.get(UpdatePolicy.HTTP_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            } finally {
                pending.cancel(true);
            }
            try (var payload = response.body()) {
                var headers = response.headers();
                Instant retryAfter = headers.firstValue("Retry-After").map(v -> retryAt(v, clock.instant())).orElse(null);
                String body = null;
                if (response.statusCode() == 200) {
                    String encoding = headers.firstValue("Content-Encoding").orElse("identity");
                    if (!encoding.equalsIgnoreCase("identity")) throw new IOException("Unsupported encoding");
                    body = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(payload.manifest())).toString();
                }
                return new Response(response.statusCode(), body, headers.firstValue("ETag").orElse(null), retryAfter);
            }
        } finally {
            client.shutdownNow();
        }
    }

    // Closing a stream inside the subscriber can cancel an HTTP/1.0 exchange before sendAsync
    // publishes its status and headers. Hand ownership to fetch, even for an empty error body.
    private record Payload(byte[] manifest, InputStream unread) implements AutoCloseable {
        @Override public void close() {
            if (unread == null) return;
            try {
                unread.close();
            } catch (IOException ignored) {
                // Preserve the response. The per-request client is shut down in fetch's finally block.
            }
        }
    }

    private static HttpResponse.BodySubscriber<Payload> bodyHandler(HttpResponse.ResponseInfo info) {
        if (info.statusCode() == 200) {
            var bytes = HttpResponse.BodySubscribers.limiting(HttpResponse.BodySubscribers.ofByteArray(), UpdateManifest.MAX_BYTES);
            return HttpResponse.BodySubscribers.mapping(bytes, data -> new Payload(data, null));
        }
        return HttpResponse.BodySubscribers.mapping(HttpResponse.BodySubscribers.ofInputStream(),
                stream -> new Payload(null, stream));
    }

    static Instant retryAt(String value, Instant now) {
        try {
            if (value.matches("[0-9]+")) {
                long seconds = 0;
                for (int i = 0; i < value.length(); i++) {
                    seconds = seconds * 10 + (value.charAt(i) - '0');
                    if (seconds >= UpdatePolicy.MAX_RETRY.toSeconds()) return now.plus(UpdatePolicy.MAX_RETRY);
                }
                return now.plusSeconds(seconds);
            }
            return UpdateSource.validRetry(ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant(), now);
        } catch (RuntimeException invalid) {
            return null;
        }
    }
}
