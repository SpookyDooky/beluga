package com.beluga.http.service;

import com.beluga.activity_logging.activitiy.RequestActivity;
import com.beluga.activity_logging.event.ActivityEvent;
import com.beluga.http.model.HttpResult;
import com.beluga.http.proxy.model.ProxyConfiguration;
import com.beluga.http.proxy.model.ProxyCredentials;
import com.beluga.http.proxy.provider.ProxyProvider;
import com.beluga.http.user_agent.provider.UserAgentProvider;
import com.beluga.logging.CloseableContext;
import com.beluga.logging.ContextKeys;
import com.beluga.logging.ContextLogger;
import com.beluga.properties.BelugaScraperProperties;
import com.beluga.properties.http.HttpProperties;
import com.beluga.util.TimingService;
import org.jsoup.Connection;
import org.jsoup.Connection.Method;
import org.jsoup.Connection.Response;
import org.jsoup.Jsoup;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.beluga.logging.ContextKeys.HTTP_METHOD;

@Service
public class HttpService {

    static {
        // By default jsoup sends requests with the JDK HttpClient. Its timeout then only covers the response headers, so a
        // server that stops sending the body blocks the read forever. With HttpURLConnection the timeout covers connecting
        // and reading the complete response. jsoup reads this property on every request.
        System.setProperty("jsoup.useHttpClient", "false");
        // The JDK disables Basic authentication for HTTPS requests tunnelled through a proxy by default, which would
        // ignore the proxy credentials for HTTPS pages. An empty value enables it again.
        System.setProperty("jdk.http.auth.tunneling.disabledSchemes", "");
    }

    private final ContextLogger logger;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final TimingService timingService;
    private final HttpProperties httpProperties;
    private final UserAgentProvider userAgentProvider;
    private final ProxyProvider proxyProvider;

    public HttpService(final ContextLogger logger,
                       final ApplicationEventPublisher applicationEventPublisher,
                       final TimingService timingService,
                       final BelugaScraperProperties belugaScraperProperties,
                       final UserAgentProvider userAgentProvider,
                       final ProxyProvider proxyProvider) {
        this.logger = logger;
        this.applicationEventPublisher = applicationEventPublisher;
        this.timingService = timingService;
        this.httpProperties = belugaScraperProperties.getHttp();
        this.userAgentProvider = userAgentProvider;
        this.proxyProvider = proxyProvider;
    }

    public Optional<HttpResult> get(final URL url) {
        return executeRequest(url, Method.GET);
    }

    private Optional<HttpResult> executeRequest(final URL url,
                                                final Method httpMethod) {
        final UUID timingUuid = timingService.start();

        try (final CloseableContext ignored = logger.withKeys(Map.of(
                ContextKeys.URL, url.toString(),
                HTTP_METHOD, httpMethod.name()
        ))) {
            logger.debug("Executing HTTP request.");

            final ProxyConfiguration proxyConfiguration = proxyProvider.getProxy();
            final Connection connection = Jsoup.connect(url.toString())
                    .method(httpMethod)
                    .userAgent(userAgentProvider.getUserAgent())
                    .proxy(proxyConfiguration.getProxy())
                    .timeout((int) httpProperties.getTimeout().toMillis())
                    .maxBodySize((int) httpProperties.getMaxBodySizeAsBytes() + 1)
                    .ignoreContentType(true);

            if (proxyConfiguration.hasCredentials()) {
                final ProxyCredentials credentials = proxyConfiguration.getCredentials();
                connection.auth(context -> context.isProxy() ? context.credentials(credentials.getUsername(), credentials.getPassword()) : null);
            }

            final Response response = connection.execute();
            final byte[] body = response.bodyAsBytes();

            publishRequestActivity(url, timingUuid, true);

            if (body.length > httpProperties.getMaxBodySizeAsBytes()) {
                logger.error("The response body exceeds the maximum of " + httpProperties.getMaxBodySizeAsBytes() + " bytes.");
                return Optional.empty();
            }

            return Optional.of(HttpResult.of(
                    response.statusCode(),
                    toUri(response.url()),
                    response.contentType(),
                    response.charset(),
                    body
            ));
        } catch (final Exception e) { // NOPMD
            logger.error("Failed to execute HTTP request.", e);
            publishRequestActivity(url, timingUuid, false);
            return Optional.empty();
        }
    }

    private URI toUri(final URL url) {
        try {
            return url.toURI();
        } catch (final URISyntaxException e) {
            logger.error("Failed to convert URL to URI", e);
            throw new IllegalArgumentException("Failed to convert URL to URI.", e);
        }
    }

    private void publishRequestActivity(final URL url,
                                        final UUID timingUuid,
                                        final boolean success) {
        applicationEventPublisher.publishEvent(new ActivityEvent(new RequestActivity(url, timingService.stop(timingUuid), success)));
    }
}
