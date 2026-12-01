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
package io.gravitee.connector.http.stub;

import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

import io.vertx.core.Handler;
import io.vertx.core.buffer.Buffer;
import io.vertx.core.http.HttpConnection;

/**
 * {@link HttpConnection} whose {@code goAway} fails through the registered exception handler.
 * <p>
 * Abstract and instantiated through {@link #create()} so that it only implements what the tests use: the
 * {@link HttpConnection} contract changes between Vert.x 5.0 and 5.2 (settings types, {@code protocolVersion()},
 * {@code shutdown(Duration)}), and the other methods are answered by Mockito.
 *
 * @author Yann TAVERNIER (yann.tavernier at graviteesource.com)
 * @author GraviteeSource Team
 */
public abstract class ThrowingOnGoAwayHttpConnection implements HttpConnection {

    private Handler<Throwable> handler;

    public static HttpConnection create() {
        return mock(ThrowingOnGoAwayHttpConnection.class, CALLS_REAL_METHODS);
    }

    @Override
    public HttpConnection goAway(long errorCode, int lastStreamId, Buffer debugData) {
        handler.handle(new RuntimeException(debugData.toString()));
        return this;
    }

    @Override
    public HttpConnection exceptionHandler(Handler<Throwable> handler) {
        this.handler = handler;
        return this;
    }
}
