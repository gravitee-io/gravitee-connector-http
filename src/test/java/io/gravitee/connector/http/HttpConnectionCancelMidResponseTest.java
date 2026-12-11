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

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.gravitee.common.http.HttpMethod;
import io.gravitee.connector.http.endpoint.HttpClientOptions;
import io.gravitee.connector.http.endpoint.HttpEndpoint;
import io.gravitee.gateway.api.ExecutionContext;
import io.gravitee.gateway.api.http.HttpHeaders;
import io.gravitee.gateway.api.proxy.ProxyRequest;
import io.gravitee.gateway.reactive.api.tracing.Tracer;
import io.gravitee.node.opentelemetry.tracer.noop.NoOpTracer;
import io.gravitee.reporter.api.http.Metrics;
import io.vertx.core.Vertx;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.HttpClient;
import io.vertx.core.net.NetServer;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;

@ExtendWith(MockitoExtension.class)
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
public class HttpConnectionCancelMidResponseTest {

    private static final String BODY_FIRST_PART = "first-part-of-the-upstream-response-body-";
    private static final String BODY_SECOND_PART = "second-part-of-the-upstream-response-body";
    private static final long QUIET_PERIOD_MS = 500;
    private static final long EXCHANGE_TIMEOUT_SECONDS = 10;

    private Vertx vertx;
    private NetServer upstream;
    private HttpClient client;

    @Mock
    private ExecutionContext context;

    @Mock
    private HttpEndpoint endpoint;

    @Mock
    private ProxyRequest request;

    @BeforeEach
    void setUp() throws Exception {
        vertx = Vertx.vertx();
        client = vertx.createHttpClient(new io.vertx.core.http.HttpClientOptions().setKeepAlive(false));

        var options = new HttpClientOptions();
        options.setKeepAlive(false);
        lenient().when(endpoint.getHttpClientOptions()).thenReturn(options);
        when(request.headers()).thenReturn(HttpHeaders.create());
        when(request.method()).thenReturn(HttpMethod.GET);
        when(request.uri()).thenReturn("http://localhost");
        when(context.getTracer()).thenReturn(new Tracer(null, new NoOpTracer()));
        lenient().when(request.metrics()).thenReturn(Metrics.on(System.currentTimeMillis()).build());

        // Declares the whole body but only writes the first half and never closes: the exchange is
        // mid-response, with body outstanding upstream, when the connection is canceled.
        upstream =
            vertx
                .createNetServer()
                .connectHandler(socket ->
                    socket.handler(upstreamRequest ->
                        socket.write(
                            Buffer.buffer(
                                "HTTP/1.1 200 OK\r\nContent-Length: " +
                                (BODY_FIRST_PART.length() + BODY_SECOND_PART.length()) +
                                "\r\n\r\n" +
                                BODY_FIRST_PART
                            )
                        )
                    )
                )
                .listen(0)
                .toCompletionStage()
                .toCompletableFuture()
                .get(EXCHANGE_TIMEOUT_SECONDS, SECONDS);
    }

    @AfterEach
    void tearDown() throws Exception {
        client.close().toCompletionStage().toCompletableFuture().get(EXCHANGE_TIMEOUT_SECONDS, SECONDS);
        upstream.close().toCompletionStage().toCompletableFuture().get(EXCHANGE_TIMEOUT_SECONDS, SECONDS);
        vertx.close().toCompletionStage().toCompletableFuture().get(EXCHANGE_TIMEOUT_SECONDS, SECONDS);
    }

    @Test
    void should_not_log_an_error_when_the_connection_is_canceled_mid_response() throws Exception {
        var logger = (Logger) LoggerFactory.getLogger(HttpConnection.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        var level = logger.getLevel();
        logger.setLevel(Level.DEBUG);

        try {
            cancelWhileTheBodyStreams();
        } finally {
            logger.setLevel(level);
            logger.detachAppender(appender);
        }

        assertThat(appender.list).noneMatch(event -> event.getLevel().isGreaterOrEqual(Level.ERROR));
        assertThat(appender.list).filteredOn(event -> event.getFormattedMessage().contains("ended by its cancellation")).hasSize(1);
    }

    private void cancelWhileTheBodyStreams() throws Exception {
        HttpConnection<HttpResponse> cut = new HttpConnection<>(endpoint, request);
        CompletableFuture<Void> canceled = new CompletableFuture<>();

        cut.responseHandler(response -> {
            response.bodyHandler(chunk -> {
                cut.cancel();
                canceled.complete(null);
            });
            response.endHandler(end -> {});
            response.resume();
        });

        cut.connect(context, client, upstream.actualPort(), "localhost", "/", connected -> cut.end(), tracker -> {});

        canceled.get(EXCHANGE_TIMEOUT_SECONDS, SECONDS);
        CompletableFuture<Void> quietPeriodElapsed = new CompletableFuture<>();
        vertx.setTimer(QUIET_PERIOD_MS, timer -> quietPeriodElapsed.complete(null));
        quietPeriodElapsed.get(EXCHANGE_TIMEOUT_SECONDS, SECONDS);
    }
}
