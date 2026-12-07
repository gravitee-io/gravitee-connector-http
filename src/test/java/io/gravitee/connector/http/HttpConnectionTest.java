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
package io.gravitee.connector.http;

import static io.gravitee.common.http.HttpHeaders.ACCEPT_ENCODING;
import static io.gravitee.common.http.HttpHeaders.CONTENT_LENGTH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.gravitee.common.component.Lifecycle;
import io.gravitee.common.http.HttpMethod;
import io.gravitee.connector.http.endpoint.HttpClientOptions;
import io.gravitee.connector.http.endpoint.HttpEndpoint;
import io.gravitee.connector.http.stub.DummyHttpClientRequest;
import io.gravitee.gateway.api.ExecutionContext;
import io.gravitee.gateway.api.http.HttpHeaderNames;
import io.gravitee.gateway.api.http.HttpHeaders;
import io.gravitee.gateway.api.proxy.ProxyRequest;
import io.gravitee.gateway.reactive.api.tracing.Tracer;
import io.gravitee.node.api.opentelemetry.Span;
import io.gravitee.node.api.opentelemetry.http.ObservableHttpClientRequest;
import io.gravitee.node.opentelemetry.tracer.OpenTelemetryTracer;
import io.gravitee.node.opentelemetry.tracer.noop.NoOpTracer;
import io.gravitee.reporter.api.http.Metrics;
import io.vertx.core.Context;
import io.vertx.core.Future;
import io.vertx.core.Handler;
import io.vertx.core.MultiMap;
import io.vertx.core.Promise;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.HttpClient;
import io.vertx.core.http.HttpClientRequest;
import io.vertx.core.http.HttpClientResponse;
import io.vertx.core.http.HttpVersion;
import io.vertx.core.impl.NoStackTraceTimeoutException;
import java.io.IOException;
import java.net.ServerSocket;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;

/**
 * @author Yann TAVERNIER (yann.tavernier at graviteesource.com)
 * @author GraviteeSource Team
 */
@ExtendWith(MockitoExtension.class)
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
public class HttpConnectionTest {

    public static final String FIRST_HEADER = "First-Header";
    public static final String SECOND_HEADER = "Second-Header";
    public static final String FIRST_HEADER_VALUE_1 = "first-header-value-1";
    public static final String FIRST_HEADER_VALUE_2 = "first-header-value-2";
    public static final String SECOND_HEADER_VALUE = "second-header-value";
    public static final String TRACEPARENT_HEADER = "traceparent";
    public static final String TRACEPARENT_HEADER_VALUE = "traceparent-value";
    protected static final String BROTLI = "br";
    private static final String BACKEND_SECRET = "s3cr3t-api-key";
    private static final String BACKEND_URI_WITH_SECRET = "https://backend.example.com/orders?api-key=" + BACKEND_SECRET;
    private static final String MASKED_BACKEND_URI = "https://backend.example.com/orders?api-key=***";
    private static final String TIMEOUT_MESSAGE_WITH_SECRET =
        "The timeout period of 10000ms has been exceeded while executing GET /orders?api-key=" + BACKEND_SECRET + " for server h:443";

    private HttpConnection<HttpResponse> cut;

    @Mock
    private ExecutionContext context;

    @Mock
    private HttpEndpoint endpoint;

    @Mock
    private ProxyRequest request;

    @Mock
    private HttpClient client;

    @Spy
    private HttpClientRequest httpClientRequest = new DummyHttpClientRequest();

    private HttpHeaders headers;
    private HttpClientOptions httpClientOptions;

    @BeforeEach
    public void setUp() {
        cut = new HttpConnection<>(endpoint, request);

        headers = HttpHeaders.create();
        headers.add(FIRST_HEADER, FIRST_HEADER_VALUE_1);
        headers.add(FIRST_HEADER, FIRST_HEADER_VALUE_2);
        headers.add(SECOND_HEADER, SECOND_HEADER_VALUE);
        headers.add(HttpHeaderNames.TRANSFER_ENCODING, "transfer_encoding");

        when(request.headers()).thenReturn(headers);
        when(request.method()).thenReturn(HttpMethod.GET);

        httpClientOptions = new HttpClientOptions();
        when(endpoint.getHttpClientOptions()).thenReturn(httpClientOptions);
        when(client.request(any())).thenReturn(Future.succeededFuture(httpClientRequest));
        when(context.getTracer()).thenReturn(new Tracer(null, new NoOpTracer()));
        when(request.uri()).thenReturn("http://host.fr");
    }

    @Test
    public void should_release_upstream_request_when_canceled_before_it_is_created() {
        Promise<HttpClientRequest> pendingRequest = Promise.promise();
        when(client.request(any())).thenReturn(pendingRequest.future());
        AtomicInteger trackedRequests = new AtomicInteger(1);

        cut.connect(context, client, getAvailablePort(), "host", "/", unused -> {}, result -> trackedRequests.decrementAndGet());
        cut.cancel();
        // The pool grants a connection only after the downstream gave up
        pendingRequest.complete(httpClientRequest);

        verify(httpClientRequest).reset(anyLong());
        assertThat(trackedRequests).hasValue(0);
    }

    @Test
    void should_end_the_request_span_when_canceled_before_the_upstream_request_is_created() {
        Promise<HttpClientRequest> pendingRequest = Promise.promise();
        when(client.request(any())).thenReturn(pendingRequest.future());
        var requestSpan = mock(Span.class);
        var nodeTracer = mock(io.gravitee.node.api.opentelemetry.Tracer.class);
        when(nodeTracer.startSpanFrom(any(), any())).thenReturn(requestSpan);
        when(context.getTracer()).thenReturn(new Tracer(null, nodeTracer));

        cut.connect(context, client, getAvailablePort(), "host", "/", unused -> {}, unused -> {});
        cut.cancel();
        pendingRequest.complete(httpClientRequest);

        verify(nodeTracer).endOnError(any(), eq(requestSpan), eq(HttpConnection.CANCELED_BEFORE_SENT_MESSAGE));
    }

    @Test
    public void should_set_metrics_message_with_vertx_connection_exception() {
        final Metrics requestMetrics = Metrics.on(System.currentTimeMillis()).build();
        requestMetrics.setApi("api-id");
        requestMetrics.setRequestId("request-id");
        when(request.metrics()).thenReturn(requestMetrics);

        cut.connect(context, client, getAvailablePort(), "host", "/", unused -> {}, result -> new AtomicInteger(1).decrementAndGet());
        // Rely on testing class ThrowingOnGoAwayHttpConnection to make the connection fail and trigger the exceptionHandler we want to test
        httpClientRequest.connection().goAway(204, 1, Buffer.buffer("💥 Connection error"));

        assertThat(requestMetrics.getMessage()).isEqualTo("💥 Connection error");
    }

    @Test
    public void should_write_upstream_headers() {
        cut.connect(context, client, getAvailablePort(), "host", "/", unused -> {}, result -> new AtomicInteger(1).decrementAndGet());

        cut.writeUpstreamHeaders();

        assertThat(headers.contains(io.vertx.core.http.HttpHeaders.TRANSFER_ENCODING)).isFalse();
        assertThat(httpClientRequest.headers().getAll(SECOND_HEADER)).hasSize(1).containsExactly(SECOND_HEADER_VALUE);

        assertThat(httpClientRequest.headers().getAll(FIRST_HEADER)).hasSize(2).containsExactly(FIRST_HEADER_VALUE_1, FIRST_HEADER_VALUE_2);
    }

    @Test
    public void should_write_upstream_headers_with_tracing_headers() {
        when(context.getTracer()).thenReturn(new Tracer(null, new DummyTracer()));

        cut.connect(context, client, getAvailablePort(), "host", "/", unused -> {}, result -> new AtomicInteger(1).decrementAndGet());

        cut.writeUpstreamHeaders();

        assertThat(headers.contains(io.vertx.core.http.HttpHeaders.TRANSFER_ENCODING)).isFalse();
        assertThat(httpClientRequest.headers().getAll(SECOND_HEADER)).hasSize(1).containsExactly(SECOND_HEADER_VALUE);

        assertThat(httpClientRequest.headers().getAll(FIRST_HEADER)).hasSize(2).containsExactly(FIRST_HEADER_VALUE_1, FIRST_HEADER_VALUE_2);

        assertThat(httpClientRequest.headers().getAll(TRACEPARENT_HEADER)).hasSize(1).containsExactly(TRACEPARENT_HEADER_VALUE);
    }

    @Test
    public void should_replace_existing_traceparent_header_when_tracing_is_enabled() {
        when(context.getTracer()).thenReturn(new Tracer(null, new DummyTracer()));

        headers.set(TRACEPARENT_HEADER, "00-existing-trace-id-existing-span-id-01");

        cut.connect(context, client, getAvailablePort(), "host", "/", unused -> {}, result -> new AtomicInteger(1).decrementAndGet());

        cut.writeUpstreamHeaders();

        assertThat(httpClientRequest.headers().getAll(TRACEPARENT_HEADER)).hasSize(1).containsExactly(TRACEPARENT_HEADER_VALUE);
    }

    @Test
    public void should_not_send_transfer_encoding_to_http2_upstream_when_streaming_body() {
        headers.set(HttpHeaderNames.TRANSFER_ENCODING, "chunked");
        doReturn(HttpVersion.HTTP_2).when(httpClientRequest).version();
        cut.connect(context, client, getAvailablePort(), "host", "/", unused -> {}, result -> new AtomicInteger(1).decrementAndGet());

        cut.write(io.gravitee.gateway.api.buffer.Buffer.buffer("body"));

        assertThat(httpClientRequest.headers().contains(HttpHeaderNames.TRANSFER_ENCODING)).isFalse();
        // Vert.x still needs to know the body has no declared length: without marking the HTTP/2 request as
        // chunked, it requires a Content-Length before the first write and fails with an IllegalStateException.
        verify(httpClientRequest).setChunked(true);
    }

    @Test
    public void should_not_mark_http2_upstream_request_chunked_when_body_has_content_length() {
        headers.set(HttpHeaderNames.CONTENT_LENGTH, "4");
        doReturn(HttpVersion.HTTP_2).when(httpClientRequest).version();
        cut.connect(context, client, getAvailablePort(), "host", "/", unused -> {}, result -> new AtomicInteger(1).decrementAndGet());

        cut.write(io.gravitee.gateway.api.buffer.Buffer.buffer("body"));

        assertThat(httpClientRequest.headers().contains(HttpHeaderNames.TRANSFER_ENCODING)).isFalse();
        verify(httpClientRequest, never()).setChunked(true);
    }

    @Test
    public void should_stream_chunked_body_to_http1_upstream() {
        headers.set(HttpHeaderNames.TRANSFER_ENCODING, "chunked");
        doReturn(HttpVersion.HTTP_1_1).when(httpClientRequest).version();
        cut.connect(context, client, getAvailablePort(), "host", "/", unused -> {}, result -> new AtomicInteger(1).decrementAndGet());

        cut.write(io.gravitee.gateway.api.buffer.Buffer.buffer("body"));

        verify(httpClientRequest).setChunked(true);
    }

    @Test
    public void should_write() {
        cut.connect(context, client, getAvailablePort(), "host", "/", unused -> {}, result -> new AtomicInteger(1).decrementAndGet());
        assertThat(httpClientRequest.headers().get(CONTENT_LENGTH)).isNull();
        cut.write(io.gravitee.gateway.api.buffer.Buffer.buffer());
        assertThat(httpClientRequest.headers().get(CONTENT_LENGTH)).isEqualTo("0");
    }

    @Test
    public void should_propagate_client_accept_encoding_header() {
        httpClientOptions.setUseCompression(false);
        httpClientOptions.setPropagateClientAcceptEncoding(true);

        headers.set(ACCEPT_ENCODING, BROTLI);
        cut.connect(context, client, getAvailablePort(), "host", "/", unused -> {}, result -> new AtomicInteger(1).decrementAndGet());

        cut.writeUpstreamHeaders();

        assertThat(httpClientRequest.headers().getAll(ACCEPT_ENCODING)).hasSize(1).containsExactly(BROTLI);
    }

    @Test
    public void should_not_propagate_client_accept_encoding_header_when_no_header() {
        httpClientOptions.setUseCompression(false);
        httpClientOptions.setPropagateClientAcceptEncoding(true);

        cut.connect(context, client, getAvailablePort(), "host", "/", unused -> {}, result -> new AtomicInteger(1).decrementAndGet());

        cut.writeUpstreamHeaders();

        assertThat(httpClientRequest.headers().getAll(ACCEPT_ENCODING)).hasSize(0);
    }

    @Test
    public void should_not_propagate_client_accept_encoding_header_when_compression_is_enabled() {
        httpClientOptions.setUseCompression(true);
        httpClientOptions.setPropagateClientAcceptEncoding(true);

        headers.set(ACCEPT_ENCODING, BROTLI);
        cut.connect(context, client, getAvailablePort(), "host", "/", unused -> {}, result -> new AtomicInteger(1).decrementAndGet());

        cut.writeUpstreamHeaders();

        assertThat(httpClientRequest.headers().getAll(ACCEPT_ENCODING)).hasSize(0);
    }

    @Test
    public void should_not_propagate_client_accept_encoding_header_when_propagate_is_disabled() {
        httpClientOptions.setUseCompression(false);
        httpClientOptions.setPropagateClientAcceptEncoding(false);

        headers.set(ACCEPT_ENCODING, BROTLI);
        cut.connect(context, client, getAvailablePort(), "host", "/", unused -> {}, result -> new AtomicInteger(1).decrementAndGet());

        cut.writeUpstreamHeaders();

        assertThat(httpClientRequest.headers().getAll(ACCEPT_ENCODING)).hasSize(0);
    }

    @Test
    public void should_rewrite_server_null_in_timeout_error_message() {
        final Metrics requestMetrics = Metrics.on(System.currentTimeMillis()).build();
        requestMetrics.setApi("api-id");
        requestMetrics.setRequestId("request-id");
        when(request.metrics()).thenReturn(requestMetrics);

        int port = getAvailablePort();
        cut.connect(context, client, port, "example.com", "/", unused -> {}, result -> new AtomicInteger(1).decrementAndGet());

        // Simulate timeout exception with "for server null" in the message
        when(client.request(any()))
            .thenReturn(
                Future.failedFuture(
                    new java.util.concurrent.TimeoutException(
                        "The timeout period of 10000ms has been exceeded while executing GET /late for server null"
                    )
                )
            );

        cut.connect(context, client, port, "example.com", "/late", unused -> {}, result -> new AtomicInteger(1).decrementAndGet());

        assertThat(requestMetrics.getMessage())
            .isEqualTo("The timeout period of 10000ms has been exceeded while executing GET /late for server example.com:" + port);
    }

    @Test
    void should_mask_the_query_values_of_the_backend_uri_when_logging_an_upstream_response_failure() {
        doReturn(BACKEND_URI_WITH_SECRET).when(httpClientRequest).absoluteURI();
        var clientResponse = mock(HttpClientResponse.class);
        when(clientResponse.headers()).thenReturn(MultiMap.caseInsensitiveMultiMap());
        cut.connect(context, client, getAvailablePort(), "host", "/", unused -> {}, unused -> {});
        cut.handleUpstreamResponse(context, Future.succeededFuture(clientResponse), unused -> {}, null);

        var logged = logsOf(
            HttpConnection.class,
            () -> captureExceptionHandler(clientResponse).handle(new RuntimeException("unparsable upstream response framing"))
        );

        assertThat(logged)
            .filteredOn(event -> event.getLevel() == Level.ERROR)
            .singleElement()
            .extracting(ILoggingEvent::getFormattedMessage)
            .asString()
            .contains(MASKED_BACKEND_URI)
            .doesNotContain(BACKEND_SECRET);
    }

    @Test
    void should_mask_the_query_values_of_the_request_target_when_logging_an_upstream_response_timeout() {
        doReturn(BACKEND_URI_WITH_SECRET).when(httpClientRequest).absoluteURI();
        var clientResponse = mock(HttpClientResponse.class);
        when(clientResponse.headers()).thenReturn(MultiMap.caseInsensitiveMultiMap());
        cut.connect(context, client, getAvailablePort(), "host", "/", unused -> {}, unused -> {});
        cut.handleUpstreamResponse(context, Future.succeededFuture(clientResponse), unused -> {}, null);

        var logged = logsOf(
            HttpConnection.class,
            () -> captureExceptionHandler(clientResponse).handle(new NoStackTraceTimeoutException(TIMEOUT_MESSAGE_WITH_SECRET))
        );

        assertThat(logged)
            .filteredOn(event -> event.getLevel() == Level.ERROR)
            .singleElement()
            .satisfies(event -> {
                assertThat(event.getFormattedMessage()).contains("GET /orders?api-key=*** for server h:443").doesNotContain(BACKEND_SECRET);
                assertThat(event.getThrowableProxy()).isNull();
            });
    }

    private static Handler<Throwable> captureExceptionHandler(HttpClientResponse clientResponse) {
        ArgumentCaptor<Handler<Throwable>> exceptionHandler = ArgumentCaptor.captor();
        verify(clientResponse).exceptionHandler(exceptionHandler.capture());
        return exceptionHandler.getValue();
    }

    private static List<ILoggingEvent> logsOf(Class<?> loggerClass, Runnable action) {
        var logger = (Logger) LoggerFactory.getLogger(loggerClass);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            action.run();
        } finally {
            logger.detachAppender(appender);
        }
        return appender.list;
    }

    private int getAvailablePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    public class DummyTracer implements io.gravitee.node.api.opentelemetry.Tracer {

        @Override
        public <R> Span startRootSpanFrom(Context context, R r) {
            return null;
        }

        @Override
        public <R> Span startSpanFrom(Context context, R r) {
            if (r instanceof ObservableHttpClientRequest observableHttpClientRequest) {
                observableHttpClientRequest.requestOptions().addHeader(TRACEPARENT_HEADER, TRACEPARENT_HEADER_VALUE);
            }

            return null;
        }

        @Override
        public <R> Span startSpanWithParentFrom(Context context, Span span, R r) {
            return null;
        }

        @Override
        public void end(Context context, Span span) {}

        @Override
        public void endOnError(Context context, Span span, Throwable throwable) {}

        @Override
        public void endOnError(Context context, Span span, String s) {}

        @Override
        public <R> void endWithResponse(Context context, Span span, R r) {}

        @Override
        public <R> void endWithResponseAndError(Context context, Span span, R r, Throwable throwable) {}

        @Override
        public <R> void endWithResponseAndError(Context context, Span span, R r, String s) {}

        @Override
        public void injectSpanContext(Context context, BiConsumer<String, String> biConsumer) {}

        @Override
        public void injectSpanContext(Context context, Span span, BiConsumer<String, String> biConsumer) {}

        @Override
        public Lifecycle.State lifecycleState() {
            return null;
        }

        @Override
        public io.gravitee.node.api.opentelemetry.Tracer start() throws Exception {
            return null;
        }

        @Override
        public io.gravitee.node.api.opentelemetry.Tracer stop() throws Exception {
            return null;
        }
    }
}
