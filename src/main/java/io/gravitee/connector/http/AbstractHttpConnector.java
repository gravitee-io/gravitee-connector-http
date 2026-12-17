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

import io.gravitee.common.http.HttpHeaders;
import io.gravitee.common.util.MultiValueMap;
import io.gravitee.connector.api.AbstractConnector;
import io.gravitee.connector.api.Connection;
import io.gravitee.connector.api.EndpointException;
import io.gravitee.connector.http.endpoint.HttpClientSslOptions;
import io.gravitee.connector.http.endpoint.HttpEndpoint;
import io.gravitee.connector.http.endpoint.HttpProxy;
import io.gravitee.connector.http.endpoint.ProtocolVersion;
import io.gravitee.connector.http.endpoint.jks.JKSKeyStore;
import io.gravitee.connector.http.endpoint.jks.JKSTrustStore;
import io.gravitee.connector.http.endpoint.pem.PEMKeyStore;
import io.gravitee.connector.http.endpoint.pem.PEMTrustStore;
import io.gravitee.connector.http.endpoint.pkcs12.PKCS12KeyStore;
import io.gravitee.connector.http.endpoint.pkcs12.PKCS12TrustStore;
import io.gravitee.connector.http.ws.WebSocketConnection;
import io.gravitee.gateway.api.ExecutionContext;
import io.gravitee.gateway.api.handler.Handler;
import io.gravitee.gateway.api.proxy.ProxyRequest;
import io.gravitee.node.api.configuration.Configuration;
import io.gravitee.node.vertx.proxy.VertxProxyOptionsUtils;
import io.vertx.core.Vertx;
import io.vertx.core.http.HttpClient;
import io.vertx.core.http.HttpClientOptions;
import io.vertx.core.http.HttpVersion;
import io.vertx.core.net.JksOptions;
import io.vertx.core.net.OpenSSLEngineOptions;
import io.vertx.core.net.PemKeyCertOptions;
import io.vertx.core.net.PemTrustOptions;
import io.vertx.core.net.PfxOptions;
import io.vertx.core.net.ProxyOptions;
import io.vertx.core.net.ProxyType;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.util.Base64;
import java.util.Map;
import java.util.StringJoiner;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author David BRASSELY (david.brassely at graviteesource.com)
 * @author GraviteeSource Team
 */
public abstract class AbstractHttpConnector<E extends HttpEndpoint> extends AbstractConnector<Connection, ProxyRequest> {

    private final Logger LOGGER = LoggerFactory.getLogger(AbstractConnector.class);

    private static final String URI_PARAM_SEPARATOR = "&";
    private static final String PLACEHOLDER_ORIGIN = "http://localhost:80";
    private static final char URI_PARAM_SEPARATOR_CHAR = '&';
    private static final char URI_PARAM_VALUE_SEPARATOR_CHAR = '=';
    private static final char URI_QUERY_DELIMITER_CHAR = '?';
    private static final CharSequence URI_QUERY_DELIMITER_CHAR_SEQUENCE = "?";

    protected static final int UNSECURE_PORT = 80;
    protected static final int SECURE_PORT = 443;

    protected final E endpoint;
    private final Configuration configuration;

    private HttpClientOptions options;

    /**
     * Dummy {@link URLStreamHandler} implementation to avoid unknown protocol issue with default implementation
     * (which knows how to handle only http and https protocol).
     */
    private final URLStreamHandler URL_HANDLER = new URLStreamHandler() {
        @Override
        protected URLConnection openConnection(URL u) {
            return null;
        }
    };

    public AbstractHttpConnector(E endpoint, Configuration configuration) {
        this.endpoint = endpoint;
        this.configuration = configuration;
    }

    protected final Map<Thread, HttpClient> httpClients = new ConcurrentHashMap<>();

    private final AtomicInteger requestTracker = new AtomicInteger(0);

    /**
     * The WebSocket client parses the target on its own and then behind the scheme, host and port, which can give a
     * different authority or path, so both forms have to be valid.
     */
    private static void checkWebSocketTarget(String target) {
        try {
            new URI(target);
            new URI(PLACEHOLDER_ORIGIN + target);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Invalid WebSocket target: " + e.getReason() + " (index " + e.getIndex() + ")");
        }
    }

    @Override
    public void request(ExecutionContext context, ProxyRequest request, Handler<Connection> connectionHandler) {
        // For Vertx HTTP client query parameters have to be passed along the URI
        final String uri = appendQueryParameters(request.uri(), request.parameters());

        // Add the endpoint reference in metrics to know which endpoint has been invoked while serving the request
        request.metrics().setEndpoint(uri);

        try {
            final URL url = new URL(null, uri, URL_HANDLER);

            final int defaultPort = isSecureProtocol(url.getProtocol()) ? SECURE_PORT : UNSECURE_PORT;
            final int port = url.getPort() != -1 ? url.getPort() : defaultPort;

            final String host = (port == UNSECURE_PORT || port == SECURE_PORT) ? url.getHost() : url.getHost() + ':' + port;

            request.headers().set(HttpHeaders.HOST, host);

            // Enhance proxy request with endpoint configuration
            if (endpoint.getHeaders() != null && !endpoint.getHeaders().isEmpty()) {
                endpoint
                    .getHeaders()
                    .forEach(header -> {
                        request.headers().set(header.getName(), header.getValue());
                    });
            }

            // Create the connector to the upstream
            final AbstractHttpConnection<HttpEndpoint> connection = create(request);

            // Grab an instance of the HTTP client
            final HttpClient client = httpClients.computeIfAbsent(Thread.currentThread(), createHttpClient());

            final String target = (url.getQuery() == null) ? url.getPath() : url.getPath() + URI_QUERY_DELIMITER_CHAR + url.getQuery();

            if (connection instanceof WebSocketConnection webSocketConnection) {
                checkWebSocketTarget(target);
                webSocketConnection.checkHeaders();
            }

            requestTracker.incrementAndGet();

            // Connect to the upstream
            connection.connect(
                context,
                client,
                port,
                url.getHost(),
                target,
                connect -> connectionHandler.handle(connection),
                result -> requestTracker.decrementAndGet()
            );
        } catch (MalformedURLException ex) {
            throw new IllegalArgumentException();
        }
    }

    protected abstract AbstractHttpConnection<HttpEndpoint> create(ProxyRequest request);

    @Override
    protected void doStart() throws Exception {
        this.options = this.createHttpClientOptions();
        printHttpClientConfiguration();
    }

    private String appendQueryParameters(String uri, MultiValueMap<String, String> parameters) {
        if (parameters != null && !parameters.isEmpty()) {
            StringJoiner parametersAsString = new StringJoiner(URI_PARAM_SEPARATOR);
            parameters.forEach((paramName, paramValues) -> {
                if (paramValues != null) {
                    for (String paramValue : paramValues) {
                        if (paramValue == null) {
                            parametersAsString.add(paramName);
                        } else {
                            parametersAsString.add(paramName + URI_PARAM_VALUE_SEPARATOR_CHAR + paramValue);
                        }
                    }
                }
            });

            if (uri.contains(URI_QUERY_DELIMITER_CHAR_SEQUENCE)) {
                return uri + URI_PARAM_SEPARATOR_CHAR + parametersAsString.toString();
            } else {
                return uri + URI_QUERY_DELIMITER_CHAR + parametersAsString.toString();
            }
        } else {
            return uri;
        }
    }

    protected HttpClientOptions createHttpClientOptions() throws EndpointException {
        HttpClientOptions options = new HttpClientOptions();

        options.setPipelining(endpoint.getHttpClientOptions().isPipelining());
        options.setKeepAlive(endpoint.getHttpClientOptions().isKeepAlive());
        options.setIdleTimeout((int) (endpoint.getHttpClientOptions().getIdleTimeout() / 1000));
        options.setKeepAliveTimeout((int) (endpoint.getHttpClientOptions().getKeepAliveTimeout() / 1000));
        options.setConnectTimeout((int) endpoint.getHttpClientOptions().getConnectTimeout());
        options.setMaxPoolSize(endpoint.getHttpClientOptions().getMaxConcurrentConnections());
        options.setTryUseCompression(endpoint.getHttpClientOptions().isUseCompression());
        options.setTryUsePerFrameWebSocketCompression(endpoint.getHttpClientOptions().isUseCompression());
        options.setTryUsePerMessageWebSocketCompression(endpoint.getHttpClientOptions().isUseCompression());
        options.setWebSocketCompressionAllowClientNoContext(endpoint.getHttpClientOptions().isUseCompression());
        options.setWebSocketCompressionRequestServerNoContext(endpoint.getHttpClientOptions().isUseCompression());
        options.setMaxHeaderSize(endpoint.getHttpClientOptions().getMaxHeaderSize());
        options.setMaxChunkSize(endpoint.getHttpClientOptions().getMaxChunkSize());
        if (endpoint.getHttpClientOptions().getVersion() == ProtocolVersion.HTTP_2) {
            options.setProtocolVersion(HttpVersion.HTTP_2);
            options.setHttp2ClearTextUpgrade(endpoint.getHttpClientOptions().isClearTextUpgrade());
            options.setHttp2MaxPoolSize(endpoint.getHttpClientOptions().getMaxConcurrentConnections());
        }

        URL target;
        try {
            target = new URL(null, endpoint.target(), URL_HANDLER);
        } catch (MalformedURLException e) {
            throw new EndpointException("Endpoint target is not valid " + LoggableUri.sanitize(endpoint.target()));
        }

        // Configure proxy
        HttpProxy proxy = endpoint.getHttpProxy();

        if (proxy != null && proxy.isEnabled()) {
            if (proxy.isUseSystemProxy()) {
                setSystemProxy(options);
            } else {
                ProxyOptions proxyOptions;
                proxyOptions = new ProxyOptions();
                proxyOptions.setHost(proxy.getHost());
                proxyOptions.setPort(proxy.getPort());
                proxyOptions.setUsername(proxy.getUsername());
                proxyOptions.setPassword(proxy.getPassword());
                proxyOptions.setType(ProxyType.valueOf(proxy.getType().name()));
                options.setProxyOptions(proxyOptions);
            }
        }

        HttpClientSslOptions sslOptions = endpoint.getHttpClientSslOptions();

        if (isSecureProtocol(target.getProtocol())) {
            // Configure SSL
            options.setSsl(true).setUseAlpn(true);

            if (configuration.getProperty("http.ssl.openssl", Boolean.class, false)) {
                options.setSslEngineOptions(new OpenSSLEngineOptions());
            }

            if (sslOptions != null) {
                options.setVerifyHost(sslOptions.isHostnameVerifier()).setTrustAll(sslOptions.isTrustAll());

                // Client trust configuration
                if (!sslOptions.isTrustAll() && sslOptions.getTrustStore() != null) {
                    switch (sslOptions.getTrustStore().getType()) {
                        case PEM:
                            PEMTrustStore pemTrustStore = (PEMTrustStore) sslOptions.getTrustStore();
                            PemTrustOptions pemTrustOptions = new PemTrustOptions();
                            if (pemTrustStore.getPath() != null && !pemTrustStore.getPath().isEmpty()) {
                                pemTrustOptions.addCertPath(pemTrustStore.getPath());
                            } else if (pemTrustStore.getContent() != null && !pemTrustStore.getContent().isEmpty()) {
                                pemTrustOptions.addCertValue(io.vertx.core.buffer.Buffer.buffer(pemTrustStore.getContent()));
                            } else {
                                throw new EndpointException("Missing PEM certificate value for endpoint " + endpoint.name());
                            }
                            options.setPemTrustOptions(pemTrustOptions);
                            break;
                        case PKCS12:
                            PKCS12TrustStore pkcs12TrustStore = (PKCS12TrustStore) sslOptions.getTrustStore();
                            PfxOptions pfxOptions = new PfxOptions();
                            pfxOptions.setPassword(pkcs12TrustStore.getPassword());
                            if (pkcs12TrustStore.getPath() != null && !pkcs12TrustStore.getPath().isEmpty()) {
                                pfxOptions.setPath(pkcs12TrustStore.getPath());
                            } else if (pkcs12TrustStore.getContent() != null && !pkcs12TrustStore.getContent().isEmpty()) {
                                byte[] decode = Base64.getDecoder().decode(pkcs12TrustStore.getContent());
                                pfxOptions.setValue(io.vertx.core.buffer.Buffer.buffer(decode));
                            } else {
                                throw new EndpointException("Missing PKCS12 value for endpoint " + endpoint.name());
                            }
                            options.setPfxTrustOptions(pfxOptions);
                            break;
                        case JKS:
                            JKSTrustStore jksTrustStore = (JKSTrustStore) sslOptions.getTrustStore();
                            JksOptions jksOptions = new JksOptions();
                            jksOptions.setPassword(jksTrustStore.getPassword());
                            if (jksTrustStore.getPath() != null && !jksTrustStore.getPath().isEmpty()) {
                                jksOptions.setPath(jksTrustStore.getPath());
                            } else if (jksTrustStore.getContent() != null && !jksTrustStore.getContent().isEmpty()) {
                                byte[] decode = Base64.getDecoder().decode(jksTrustStore.getContent());
                                jksOptions.setValue(io.vertx.core.buffer.Buffer.buffer(decode));
                            } else {
                                throw new EndpointException("Missing JKS value for endpoint " + endpoint.name());
                            }
                            options.setTrustStoreOptions(jksOptions);
                            break;
                    }
                }

                // Client authentication configuration
                if (sslOptions.getKeyStore() != null) {
                    switch (sslOptions.getKeyStore().getType()) {
                        case PEM:
                            PEMKeyStore pemKeyStore = (PEMKeyStore) sslOptions.getKeyStore();
                            PemKeyCertOptions pemKeyCertOptions = new PemKeyCertOptions();
                            if (pemKeyStore.getCertPath() != null && !pemKeyStore.getCertPath().isEmpty()) {
                                pemKeyCertOptions.setCertPath(pemKeyStore.getCertPath());
                            } else if (pemKeyStore.getCertContent() != null && !pemKeyStore.getCertContent().isEmpty()) {
                                pemKeyCertOptions.setCertValue(io.vertx.core.buffer.Buffer.buffer(pemKeyStore.getCertContent()));
                            }
                            if (pemKeyStore.getKeyPath() != null && !pemKeyStore.getKeyPath().isEmpty()) {
                                pemKeyCertOptions.setKeyPath(pemKeyStore.getKeyPath());
                            } else if (pemKeyStore.getKeyContent() != null && !pemKeyStore.getKeyContent().isEmpty()) {
                                pemKeyCertOptions.setKeyValue(io.vertx.core.buffer.Buffer.buffer(pemKeyStore.getKeyContent()));
                            }
                            options.setPemKeyCertOptions(pemKeyCertOptions);
                            break;
                        case PKCS12:
                            PKCS12KeyStore pkcs12KeyStore = (PKCS12KeyStore) sslOptions.getKeyStore();
                            PfxOptions pfxOptions = new PfxOptions();
                            pfxOptions.setPassword(pkcs12KeyStore.getPassword());
                            if (pkcs12KeyStore.getPath() != null && !pkcs12KeyStore.getPath().isEmpty()) {
                                pfxOptions.setPath(pkcs12KeyStore.getPath());
                            } else if (pkcs12KeyStore.getContent() != null && !pkcs12KeyStore.getContent().isEmpty()) {
                                byte[] decode = Base64.getDecoder().decode(pkcs12KeyStore.getContent());
                                pfxOptions.setValue(io.vertx.core.buffer.Buffer.buffer(decode));
                            }
                            options.setPfxKeyCertOptions(pfxOptions);
                            break;
                        case JKS:
                            JKSKeyStore jksKeyStore = (JKSKeyStore) sslOptions.getKeyStore();
                            JksOptions jksOptions = new JksOptions();
                            jksOptions.setPassword(jksKeyStore.getPassword());
                            if (jksKeyStore.getPath() != null && !jksKeyStore.getPath().isEmpty()) {
                                jksOptions.setPath(jksKeyStore.getPath());
                            } else if (jksKeyStore.getContent() != null && !jksKeyStore.getContent().isEmpty()) {
                                byte[] decode = Base64.getDecoder().decode(jksKeyStore.getContent());
                                jksOptions.setValue(io.vertx.core.buffer.Buffer.buffer(decode));
                            }
                            options.setKeyStoreOptions(jksOptions);
                            break;
                    }
                }
            }
        }

        return options;
    }

    @Override
    protected void doStop() throws Exception {
        LOGGER.debug(
            "Shutdown of HTTP Client for endpoint[{}] target[{}] requests[{}]",
            endpoint.name(),
            LoggableUri.of(endpoint.target()),
            requestTracker.get()
        );

        if (requestTracker.get() > 0) {
            LOGGER.warn(
                "Cancel requests[{}] for endpoint[{}] target[{}]",
                requestTracker.get(),
                endpoint.name(),
                LoggableUri.of(endpoint.target())
            );
        }

        httpClients
            .values()
            .forEach(httpClient -> {
                try {
                    httpClient.close();
                } catch (IllegalStateException ise) {
                    LOGGER.warn(ise.getMessage());
                }
            });
    }

    private Function<Thread, HttpClient> createHttpClient() {
        return thread -> Vertx.currentContext().owner().createHttpClient(options);
    }

    /**
     * Check if input protocol is secure or not based on its last character ('s' for secure).
     * Also, to be considered as secure the length of protocol's name the must be at least 2 characters to avoid considering `ws` as secure.
     * ⚠️ This method is implemented using `charAt` and `length` methods for performance reasons. Be very careful when changing this method.
     *
     * @param protocol the protocol to check
     * @return true if protocol is secure, false otherwise
     */
    protected static boolean isSecureProtocol(String protocol) {
        return protocol.charAt(protocol.length() - 1) == 's' && protocol.length() > 2;
    }

    private void printHttpClientConfiguration() {
        LOGGER.debug("Create HTTP connector with configuration: ");
        LOGGER.debug(
            "\t" +
            options.getProtocolVersion() +
            " {" +
            "ConnectTimeout='" +
            options.getConnectTimeout() +
            '\'' +
            ", KeepAlive='" +
            options.isKeepAlive() +
            '\'' +
            ", KeepAliveTimeout='" +
            options.getKeepAliveTimeout() +
            '\'' +
            ", IdleTimeout='" +
            options.getIdleTimeout() +
            '\'' +
            ", MaxChunkSize='" +
            options.getMaxChunkSize() +
            '\'' +
            ", MaxPoolSize='" +
            options.getMaxPoolSize() +
            '\'' +
            ", MaxWaitQueueSize='" +
            options.getMaxWaitQueueSize() +
            '\'' +
            ", Pipelining='" +
            options.isPipelining() +
            '\'' +
            ", PipeliningLimit='" +
            options.getPipeliningLimit() +
            '\'' +
            ", TryUseCompression='" +
            options.isTryUseCompression() +
            '\'' +
            '}'
        );

        if (options.isSsl()) {
            LOGGER.debug("\tSSL {" + "TrustAll='" + options.isTrustAll() + '\'' + ", VerifyHost='" + options.isVerifyHost() + '\'' + '}');
        }

        if (options.getProxyOptions() != null) {
            LOGGER.debug(
                "\tProxy {" +
                "Type='" +
                options.getProxyOptions().getType() +
                ", Host='" +
                options.getProxyOptions().getHost() +
                '\'' +
                ", Port='" +
                options.getProxyOptions().getPort() +
                '\'' +
                '}'
            );
        }
    }

    private void setSystemProxy(HttpClientOptions options) {
        try {
            options.setProxyOptions(VertxProxyOptionsUtils.buildProxyOptions(configuration));
        } catch (Exception e) {
            LOGGER.warn(
                "A service endpoint (name[{}] type[{}] target[{}]) requires a system proxy to be defined but some configurations are missing or not well defined: {}",
                endpoint.name(),
                endpoint.type(),
                LoggableUri.of(endpoint.target()),
                e.getMessage()
            );
            LOGGER.warn("Ignoring system proxy");
        }
    }
}
