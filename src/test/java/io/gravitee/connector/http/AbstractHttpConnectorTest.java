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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.gravitee.connector.api.AbstractConnector;
import io.gravitee.connector.api.EndpointException;
import io.gravitee.connector.http.endpoint.HttpEndpoint;
import io.gravitee.gateway.api.proxy.ProxyRequest;
import io.gravitee.node.api.configuration.Configuration;
import io.vertx.core.http.HttpClientOptions;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

class TestHttpConnector extends AbstractHttpConnector<HttpEndpoint> {

    public TestHttpConnector(HttpEndpoint endpoint, Configuration configuration) {
        super(endpoint, configuration);
    }

    @Override
    protected AbstractHttpConnection<HttpEndpoint> create(ProxyRequest request) {
        return null;
    }
}

public class AbstractHttpConnectorTest {

    private static final String TARGET_SECRET = "s3cr3t-api-key";

    @Test
    public void createHttpClientOptions_DoesntEnableSSLForWsProtocol() throws Exception {
        HttpEndpoint endpoint = new HttpEndpoint(null, "Endpoint", "ws://localhost:8080/api");
        Configuration configuration = mock(Configuration.class);
        AbstractHttpConnector<HttpEndpoint> connector = new TestHttpConnector(endpoint, configuration);
        HttpClientOptions result = connector.createHttpClientOptions();
        assertThat(result.isSsl()).isFalse();
    }

    @Test
    public void isSecureProtocol_ReturnTrueForHttpsAndWss() {
        assertThat(TestHttpConnector.isSecureProtocol("https")).isTrue();
        assertThat(TestHttpConnector.isSecureProtocol("wss")).isTrue();
    }

    @Test
    public void isSecureProtocol_ReturnFalseForHttpAndWs() {
        assertThat(TestHttpConnector.isSecureProtocol("http")).isFalse();
        assertThat(TestHttpConnector.isSecureProtocol("ws")).isFalse();
    }

    @Test
    public void createHttpClientOptions_MasksTheQueryValuesOfAnInvalidTarget() {
        HttpEndpoint endpoint = new HttpEndpoint(null, "Endpoint", "backend.example.com/orders?api-key=" + TARGET_SECRET);
        AbstractHttpConnector<HttpEndpoint> connector = new TestHttpConnector(endpoint, mock(Configuration.class));

        assertThatThrownBy(connector::createHttpClientOptions)
            .isInstanceOf(EndpointException.class)
            .hasMessage("Endpoint target is not valid backend.example.com/orders?api-key=***");
    }

    @Test
    public void createHttpClientOptions_MasksTheQueryValuesOfTheTargetWhenTheSystemProxyIsNotConfigured() throws Exception {
        String json =
            "{\"name\":\"Endpoint\",\"target\":\"https://backend.example.com/orders?api-key=" +
            TARGET_SECRET +
            "\",\"proxy\":{\"enabled\":true,\"useSystemProxy\":true}}";
        HttpEndpoint endpoint = new ObjectMapper().readValue(json, HttpEndpoint.class);
        // No system proxy property is set, every other property takes its default value.
        Configuration configuration = mock(
            Configuration.class,
            invocation -> invocation.getArguments().length == 3 ? invocation.getArgument(2) : null
        );
        AbstractHttpConnector<HttpEndpoint> connector = new TestHttpConnector(endpoint, configuration);

        List<ILoggingEvent> logged = logsOf(AbstractConnector.class, connector::createHttpClientOptions);

        assertThat(logged)
            .filteredOn(event -> event.getLevel() == Level.WARN)
            .extracting(ILoggingEvent::getFormattedMessage)
            .anySatisfy(message -> assertThat(message).contains("target[https://backend.example.com/orders?api-key=***]"))
            .noneSatisfy(message -> assertThat(message).contains(TARGET_SECRET));
    }

    private static List<ILoggingEvent> logsOf(Class<?> loggerClass, ThrowingAction action) throws Exception {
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

    @FunctionalInterface
    private interface ThrowingAction {
        void run() throws Exception;
    }
}
