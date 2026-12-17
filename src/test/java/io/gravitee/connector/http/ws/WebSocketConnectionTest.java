/*
 * Copyright © 2015 The Gravitee team (http://gravitee.io)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.gravitee.connector.http.ws;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.gravitee.common.http.HttpMethod;
import io.gravitee.common.http.HttpStatusCode;
import io.gravitee.connector.http.HttpConnector;
import io.gravitee.connector.http.endpoint.HttpClientOptions;
import io.gravitee.connector.http.endpoint.HttpEndpoint;
import io.gravitee.gateway.api.ExecutionContext;
import io.gravitee.gateway.api.http.HttpHeaders;
import io.gravitee.gateway.api.proxy.ws.WebSocketProxyRequest;
import io.gravitee.node.api.configuration.Configuration;
import io.gravitee.reporter.api.http.Metrics;
import io.vertx.core.Context;
import io.vertx.core.Vertx;
import io.vertx.core.http.HttpClient;
import io.vertx.core.http.HttpServer;
import io.vertx.core.http.HttpServerOptions;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Proxies a WebSocket through the connector to a real upstream that supports per-message deflate,
 * with a downstream client that offers compression the way browsers do.
 */
class WebSocketConnectionTest {

    private static final String SEC_WEBSOCKET_EXTENSIONS = "Sec-WebSocket-Extensions";
    private static final String CLIENT_OFFER = "permessage-deflate; client_max_window_bits";
    private static final String MESSAGE = "hello from upstream ".repeat(20);
    private static final int MAX_CONNECTIONS = 2;
    private static final String CLOSED = "<connection closed before any message>";

    private Vertx vertx;
    private HttpServer upstream;
    private HttpConnector connector;

    private final CompletableFuture<String> upstreamOffer = new CompletableFuture<>();
    private final CompletableFuture<String> relayed = new CompletableFuture<>();
    private final CompletableFuture<Void> upstreamClosed = new CompletableFuture<>();
    private final CompletableFuture<Void> closedDownstream = new CompletableFuture<>();
    private final AtomicBoolean handedOver = new AtomicBoolean();
    private final AtomicInteger tracked = new AtomicInteger();

    private Context context;
    private WebSocketProxyRequest downstream;
    private HttpClient client;

    @BeforeEach
    void setUp() throws Exception {
        vertx = Vertx.vertx();
        context = vertx.getOrCreateContext();
        downstream = downstream();
        client = vertx.createHttpClient();
        upstream =
            vertx
                .createHttpServer(new HttpServerOptions().setPerMessageWebSocketCompressionSupported(true))
                .webSocketHandler(ws -> {
                    String offer = ws.headers().get(SEC_WEBSOCKET_EXTENSIONS);
                    upstreamOffer.complete(offer == null ? "" : offer);
                    ws.closeHandler(v -> upstreamClosed.complete(null));
                    ws.writeTextMessage(MESSAGE);
                })
                .listen(0, "localhost")
                .toCompletionStage()
                .toCompletableFuture()
                .get(5, TimeUnit.SECONDS);
    }

    @AfterEach
    void tearDown() throws Exception {
        if (connector != null) {
            connector.stop();
        }
        vertx.close().toCompletionStage().toCompletableFuture().get(5, TimeUnit.SECONDS);
    }

    @Test
    void should_relay_compressed_upstream_messages_when_compression_is_enabled() throws Exception {
        proxyThroughConnector(true);

        assertThat(relayed.get(5, TimeUnit.SECONDS)).isEqualTo(MESSAGE);
        assertThat(upstreamOffer.get(5, TimeUnit.SECONDS)).contains("permessage-deflate");
    }

    @Test
    void should_not_offer_compression_upstream_when_compression_is_disabled() throws Exception {
        proxyThroughConnector(false);

        assertThat(relayed.get(5, TimeUnit.SECONDS)).isEqualTo(MESSAGE);
        assertThat(upstreamOffer.get(5, TimeUnit.SECONDS)).doesNotContain("deflate");
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "/", "?a=b", "/ws?a=b%20c&d=%3C", "/a%2Fb//c", "/ws/" })
    void should_relay_messages_for_a_valid_target(String pathAndQuery) throws Exception {
        proxyThroughConnector(false, "http://localhost:" + upstream.actualPort() + pathAndQuery);

        assertThat(relayed.get(5, TimeUnit.SECONDS)).isEqualTo(MESSAGE);
    }

    @ParameterizedTest
    @ValueSource(strings = { "/ws?a=<", "/ws/a b", "//[::1]/x", "//" })
    void should_refuse_a_target_that_is_not_a_valid_uri(String pathAndQuery) throws Exception {
        CompletableFuture<Void> requested = proxyThroughConnector(false, "http://localhost:" + upstream.actualPort() + pathAndQuery);

        assertThatThrownBy(() -> requested.get(5, TimeUnit.SECONDS))
            .rootCause()
            .isInstanceOf(IllegalArgumentException.class)
            .message()
            .startsWith("Invalid WebSocket target: ")
            .doesNotContain(pathAndQuery);
    }

    @ParameterizedTest
    @CsvSource({ "'', value", "X-Custom, ' value'" })
    void should_refuse_headers_that_are_not_valid(String name, String value) throws Exception {
        downstream.headers().add(name, value);

        CompletableFuture<Void> requested = proxyThroughConnector(false, "http://localhost:" + upstream.actualPort() + "/ws");

        assertThatThrownBy(() -> requested.get(5, TimeUnit.SECONDS))
            .rootCause()
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Invalid WebSocket headers");
    }

    @Test
    void should_not_check_headers_that_are_not_relayed() throws Exception {
        downstream.headers().set("TE", " trailers");

        proxyThroughConnector(false, "http://localhost:" + upstream.actualPort() + "/ws");

        assertThat(relayed.get(5, TimeUnit.SECONDS)).isEqualTo(MESSAGE);
    }

    @Test
    void should_relay_messages_after_requests_that_are_not_valid() throws Exception {
        String validTarget = "http://localhost:" + upstream.actualPort() + "/ws";
        startConnector(false, validTarget);

        for (int i = 0; i < MAX_CONNECTIONS; i++) {
            when(downstream.uri()).thenReturn(validTarget + "?a=<");
            assertThat(request()).failsWithin(5, TimeUnit.SECONDS);
        }

        when(downstream.uri()).thenReturn(validTarget);
        downstream.headers().add("", "value");
        for (int i = 0; i < MAX_CONNECTIONS; i++) {
            assertThat(request()).failsWithin(5, TimeUnit.SECONDS);
        }

        downstream.headers().remove("");
        assertThat(request()).succeedsWithin(5, TimeUnit.SECONDS);
        assertThat(relayed.get(5, TimeUnit.SECONDS)).isEqualTo(MESSAGE);
    }

    @Test
    void should_release_the_request_once_when_the_upstream_refuses_the_handshake() throws Exception {
        upstream =
            vertx
                .createHttpServer()
                .requestHandler(request -> request.response().setStatusCode(HttpStatusCode.NOT_FOUND_404).end())
                .listen(0, "localhost")
                .toCompletionStage()
                .toCompletableFuture()
                .get(5, TimeUnit.SECONDS);

        connect(connection -> {});

        verify(downstream, timeout(5000)).reject(HttpStatusCode.NOT_FOUND_404);
        drainEventLoop();
        assertThat(tracked).hasValue(1);
    }

    @Test
    void should_close_upstream_when_the_downstream_upgrade_fails() throws Exception {
        when(downstream.upgrade()).thenReturn(CompletableFuture.failedFuture(new IllegalStateException("upgrade refused")));

        connect(connection -> {});

        upstreamClosed.get(5, TimeUnit.SECONDS);
        assertThat(handedOver).isFalse();
        assertThat(tracked).hasValue(1);
    }

    @Test
    void should_close_upstream_when_the_downstream_upgrade_throws() throws Exception {
        when(downstream.upgrade()).thenThrow(new IllegalStateException("upgrade refused"));

        connect(connection -> {});

        upstreamClosed.get(5, TimeUnit.SECONDS);
        assertThat(handedOver).isFalse();
        assertThat(tracked).hasValue(1);
    }

    @Test
    void should_close_both_sides_when_the_connection_cannot_be_handed_over() throws Exception {
        connect(connection -> {
            throw new IllegalStateException("not handed over");
        });

        upstreamClosed.get(5, TimeUnit.SECONDS);
        // Once for the failure, once for the upstream being closed.
        verify(downstream, timeout(5000).times(2)).close();
        drainEventLoop();
        assertThat(tracked).hasValue(1);
    }

    @Test
    void should_close_both_sides_when_the_relay_cannot_be_set_up() throws Exception {
        when(downstream.frameHandler(any())).thenThrow(new IllegalStateException("no relay"));

        connect(connection -> {});

        upstreamClosed.get(5, TimeUnit.SECONDS);
        closedDownstream.get(5, TimeUnit.SECONDS);
        assertThat(handedOver).isFalse();
        assertThat(tracked).hasValue(1);
    }

    @Test
    void should_release_the_request_once_when_the_relay_breaks() throws Exception {
        client = vertx.createHttpClient(new io.vertx.core.http.HttpClientOptions().setMaxWebSocketFrameSize(MESSAGE.length() - 1));

        connect(connection -> {});

        closedDownstream.get(5, TimeUnit.SECONDS);
        drainEventLoop();
        verify(downstream, atLeastOnce()).reject(HttpStatusCode.BAD_REQUEST_400);
        assertThat(tracked).hasValue(1);
    }

    @Test
    void should_close_both_sides_when_cancelled_while_being_handed_over() throws Exception {
        connect(WebSocketConnection::cancel);

        upstreamClosed.get(5, TimeUnit.SECONDS);
        closedDownstream.get(5, TimeUnit.SECONDS);
        drainEventLoop();
        assertThat(tracked).hasValue(1);
    }

    @Test
    void should_keep_relaying_when_cancelled_after_being_handed_over() throws Exception {
        connect(connection -> connection.responseHandler(response -> connection.cancel()));

        assertThat(relayed.get(5, TimeUnit.SECONDS)).isEqualTo(MESSAGE);
        assertThat(upstreamClosed).isNotDone();
        assertThat(tracked).hasValue(0);
    }

    private void connect(Consumer<WebSocketConnection> onHandOver) {
        WebSocketConnection connection = new WebSocketConnection(mock(HttpEndpoint.class), downstream);
        context.runOnContext(v ->
            connection.connect(
                mock(ExecutionContext.class),
                client,
                upstream.actualPort(),
                "localhost",
                "/ws",
                connected -> {
                    handedOver.set(true);
                    onHandOver.accept(connection);
                },
                done -> tracked.incrementAndGet()
            )
        );
    }

    /** Everything already queued on the connection's event loop has run when this returns. */
    private void drainEventLoop() throws Exception {
        CompletableFuture<Void> drained = new CompletableFuture<>();
        context.runOnContext(v -> drained.complete(null));
        drained.get(5, TimeUnit.SECONDS);
    }

    private void proxyThroughConnector(boolean useCompression) throws Exception {
        proxyThroughConnector(useCompression, "http://localhost:" + upstream.actualPort() + "/ws");
    }

    private CompletableFuture<Void> proxyThroughConnector(boolean useCompression, String target) throws Exception {
        startConnector(useCompression, target);
        return request();
    }

    private void startConnector(boolean useCompression, String target) throws Exception {
        HttpClientOptions clientOptions = new HttpClientOptions();
        clientOptions.setUseCompression(useCompression);
        clientOptions.setMaxConcurrentConnections(MAX_CONNECTIONS);
        HttpEndpoint endpoint = mock(HttpEndpoint.class);
        when(endpoint.getHttpClientOptions()).thenReturn(clientOptions);
        when(endpoint.target()).thenReturn(target);

        Configuration configuration = mock(Configuration.class);
        lenient().when(configuration.getProperty("http.ssl.openssl", Boolean.class, false)).thenReturn(false);

        when(downstream.uri()).thenReturn(target);

        connector = new HttpConnector(endpoint, configuration);
        connector.start();
    }

    /** Completes once the connector has taken the request, or fails with what it threw. */
    private CompletableFuture<Void> request() {
        CompletableFuture<Void> requested = new CompletableFuture<>();
        context.runOnContext(v -> {
            try {
                connector.request(mock(ExecutionContext.class), downstream, connection -> {});
                requested.complete(null);
            } catch (Exception e) {
                requested.completeExceptionally(e);
            }
        });
        return requested;
    }

    private WebSocketProxyRequest downstream() {
        HttpHeaders headers = HttpHeaders.create();
        headers.set("Connection", "Upgrade");
        headers.set("Upgrade", "websocket");
        headers.set("Sec-WebSocket-Version", "13");
        headers.set("Sec-WebSocket-Key", "dGhlIHNhbXBsZSBub25jZQ==");
        headers.set(SEC_WEBSOCKET_EXTENSIONS, CLIENT_OFFER);

        WebSocketProxyRequest downstream = mock(WebSocketProxyRequest.class);
        when(downstream.method()).thenReturn(HttpMethod.GET);
        when(downstream.headers()).thenReturn(headers);
        when(downstream.metrics()).thenReturn(Metrics.on(0L).build());
        when(downstream.upgrade()).thenReturn(CompletableFuture.completedFuture(downstream));
        when(downstream.write(any()))
            .thenAnswer(invocation -> {
                io.gravitee.gateway.api.ws.WebSocketFrame frame = invocation.getArgument(0);
                if (frame.type() == io.gravitee.gateway.api.ws.WebSocketFrame.Type.TEXT) {
                    relayed.complete(frame.data().toString());
                }
                return downstream;
            });
        when(downstream.close())
            .thenAnswer(invocation -> {
                relayed.complete(CLOSED);
                closedDownstream.complete(null);
                return downstream;
            });
        return downstream;
    }
}
