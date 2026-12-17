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

import io.gravitee.common.http.HttpStatusCode;
import io.gravitee.connector.api.Connection;
import io.gravitee.connector.api.response.StatusResponse;
import io.gravitee.connector.http.AbstractHttpConnection;
import io.gravitee.connector.http.endpoint.HttpEndpoint;
import io.gravitee.gateway.api.ExecutionContext;
import io.gravitee.gateway.api.buffer.Buffer;
import io.gravitee.gateway.api.handler.Handler;
import io.gravitee.gateway.api.proxy.ProxyRequest;
import io.gravitee.gateway.api.proxy.ws.WebSocketProxyRequest;
import io.gravitee.gateway.api.stream.WriteStream;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.util.AsciiString;
import io.vertx.core.http.HttpClient;
import io.vertx.core.http.UpgradeRejectedException;
import io.vertx.core.http.WebSocket;
import io.vertx.core.http.WebSocketClient;
import io.vertx.core.http.WebSocketConnectOptions;
import io.vertx.core.internal.buffer.BufferInternal;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * @author David BRASSELY (david.brassely at graviteesource.com)
 * @author GraviteeSource Team
 */
public class WebSocketConnection extends AbstractHttpConnection<HttpEndpoint> {

    private static final Set<CharSequence> WS_HOP_HEADERS;

    static {
        Set<CharSequence> wsHopHeaders = new HashSet<>();

        // Hop-by-hop headers Websocket
        wsHopHeaders.add(HttpHeaderNames.KEEP_ALIVE);
        wsHopHeaders.add(HttpHeaderNames.PROXY_AUTHORIZATION);
        wsHopHeaders.add(HttpHeaderNames.PROXY_AUTHENTICATE);
        wsHopHeaders.add(HttpHeaderNames.PROXY_CONNECTION);
        wsHopHeaders.add(HttpHeaderNames.TE);
        wsHopHeaders.add(HttpHeaderNames.TRAILER);

        // Extensions are negotiated per hop: the upstream must only see what the gateway's own
        // client can handle, not what the downstream client offered.
        wsHopHeaders.add(HttpHeaderNames.SEC_WEBSOCKET_EXTENSIONS);

        WS_HOP_HEADERS = Collections.unmodifiableSet(wsHopHeaders);
    }

    private final WebSocketProxyRequest wsProxyRequest;

    /** The upstream WebSocket, until the connection has been handed over to the gateway. */
    private volatile WebSocket pendingUpstream;

    public WebSocketConnection(HttpEndpoint endpoint, ProxyRequest request) {
        super(endpoint);
        this.wsProxyRequest = (WebSocketProxyRequest) request;
    }

    /**
     * Applies the checks that the handshake makes on the name and value of each relayed header.
     *
     * @throws IllegalArgumentException if one is not valid
     */
    public void checkHeaders() {
        final DefaultHttpHeaders handshakeHeaders = new DefaultHttpHeaders();
        try {
            wsProxyRequest
                .headers()
                .forEach(header -> {
                    if (!isHopHeader(header.getKey())) {
                        handshakeHeaders.add(header.getKey(), header.getValue());
                    }
                });
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid WebSocket headers");
        }
    }

    private static boolean isHopHeader(String name) {
        return WS_HOP_HEADERS.stream().anyMatch(hopHeader -> AsciiString.contentEqualsIgnoreCase(hopHeader, name));
    }

    @Override
    public void connect(
        final ExecutionContext context,
        HttpClient httpClient,
        int port,
        String host,
        String uri,
        Handler<Void> connectionHandler,
        Handler<Void> tracker
    ) {
        throw new UnsupportedOperationException("Not supported.");
    }

    @Override
    public void connect(
        ExecutionContext context,
        WebSocketClient webSocketClient,
        int port,
        String host,
        String uri,
        Handler<Void> connectionHandler,
        Handler<Void> tracker
    ) {
        final AtomicBoolean released = new AtomicBoolean();
        final Handler<Void> releaseOnce = v -> {
            if (released.compareAndSet(false, true)) {
                tracker.handle(null);
            }
        };

        // Remove hop-by-hop headers.
        for (CharSequence header : WS_HOP_HEADERS) {
            wsProxyRequest.headers().remove(header);
        }

        WebSocketConnectOptions options = new WebSocketConnectOptions().setHost(host).setPort(port).setURI(uri);

        // Add subprotocols based on the ones specified in the request headers
        if (wsProxyRequest.headers().contains(HttpHeaderNames.SEC_WEBSOCKET_PROTOCOL)) {
            wsProxyRequest.headers().getAll(HttpHeaderNames.SEC_WEBSOCKET_PROTOCOL).forEach(options::addSubProtocol);
        }

        wsProxyRequest.headers().forEach(entry -> options.addHeader(entry.getKey(), entry.getValue()));

        webSocketClient
            .connect(options)
            .onComplete(event -> {
                if (event.succeeded()) {
                    pendingUpstream = event.result();
                    event.result().pause();
                    // The client -> gateway connection must be upgraded now that the one between gateway -> upstream
                    // has been accepted
                    CompletableFuture.completedFuture(null)
                        .thenCompose(v -> wsProxyRequest.upgrade())
                        .thenAccept(webSocketProxyRequest -> {
                            // From server to client
                            wsProxyRequest.frameHandler(frame -> {
                                if (frame.type() == io.gravitee.gateway.api.ws.WebSocketFrame.Type.BINARY) {
                                    event
                                        .result()
                                        .writeFrame(
                                            io.vertx.core.http.WebSocketFrame.binaryFrame(
                                                BufferInternal.buffer(frame.data().getNativeBuffer()),
                                                frame.isFinal()
                                            )
                                        );
                                } else if (frame.type() == io.gravitee.gateway.api.ws.WebSocketFrame.Type.TEXT) {
                                    event
                                        .result()
                                        .writeFrame(io.vertx.core.http.WebSocketFrame.textFrame(frame.data().toString(), frame.isFinal()));
                                } else if (frame.type() == io.gravitee.gateway.api.ws.WebSocketFrame.Type.CONTINUATION) {
                                    event
                                        .result()
                                        .writeFrame(
                                            io.vertx.core.http.WebSocketFrame.continuationFrame(
                                                io.vertx.core.buffer.Buffer.buffer(frame.data().toString()),
                                                frame.isFinal()
                                            )
                                        );
                                } else if (frame.type() == io.gravitee.gateway.api.ws.WebSocketFrame.Type.PING) {
                                    event
                                        .result()
                                        .writeFrame(
                                            io.vertx.core.http.WebSocketFrame.pingFrame(
                                                io.vertx.core.buffer.Buffer.buffer(frame.data().toString())
                                            )
                                        );
                                } else if (frame.type() == io.gravitee.gateway.api.ws.WebSocketFrame.Type.PONG) {
                                    event
                                        .result()
                                        .writeFrame(
                                            io.vertx.core.http.WebSocketFrame.pongFrame(
                                                io.vertx.core.buffer.Buffer.buffer(frame.data().toString())
                                            )
                                        );
                                }
                            });

                            wsProxyRequest.closeHandler(result -> event.result().close());

                            // From client to server
                            event.result().frameHandler(frame -> wsProxyRequest.write(new WebSocketFrame(frame)));

                            event
                                .result()
                                .closeHandler(event1 -> {
                                    wsProxyRequest.close();
                                    releaseOnce.handle(null);
                                });

                            event
                                .result()
                                .exceptionHandler(throwable -> {
                                    wsProxyRequest.reject(HttpStatusCode.BAD_REQUEST_400);
                                    sendToClient(new StatusResponse(HttpStatusCode.BAD_REQUEST_400));
                                    releaseOnce.handle(null);
                                });

                            connectionHandler.handle(null);
                            pendingUpstream = null;

                            // Tell the reactor that the request has been handled by the HTTP client
                            sendToClient(new SwitchProtocolProxyResponse());

                            event.result().resume();
                        })
                        .exceptionally(throwable -> {
                            // The upstream WebSocket is kept only for a client that is connected to it.
                            event.result().close();
                            wsProxyRequest.close();
                            releaseOnce.handle(null);
                            return null;
                        });
                } else {
                    connectionHandler.handle(null);

                    if (event.cause() instanceof UpgradeRejectedException) {
                        wsProxyRequest.reject(((UpgradeRejectedException) event.cause()).getStatus());
                        sendToClient(new StatusResponse(((UpgradeRejectedException) event.cause()).getStatus()));
                    } else {
                        wsProxyRequest.reject(HttpStatusCode.BAD_GATEWAY_502);
                        sendToClient(new StatusResponse(HttpStatusCode.BAD_GATEWAY_502));
                    }

                    releaseOnce.handle(null);
                }
            });
    }

    /**
     * Closes the upstream WebSocket when the gateway gives up while the connection is being handed over. From then on,
     * each side closes the other one.
     */
    @Override
    public Connection cancel() {
        final WebSocket upstream = pendingUpstream;
        if (upstream != null) {
            upstream.close();
        }
        return this;
    }

    @Override
    public WriteStream<Buffer> write(Buffer content) {
        return this;
    }

    @Override
    public void end() {}
}
