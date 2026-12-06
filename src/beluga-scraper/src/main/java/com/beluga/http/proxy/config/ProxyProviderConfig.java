package com.beluga.http.proxy.config;

import com.beluga.http.proxy.factory.ProxyConfigurationFactory;
import com.beluga.http.proxy.model.ProxyConfiguration;
import com.beluga.http.proxy.provider.FixedProxyProvider;
import com.beluga.http.proxy.provider.ProxyProvider;
import com.beluga.http.proxy.provider.RandomProxyProvider;
import com.beluga.http.proxy.provider.RoundRobinProxyProvider;
import com.beluga.properties.BelugaScraperProperties;
import com.beluga.properties.http.proxy.ProxyProperties;
import com.beluga.properties.http.proxy.ProxyRotationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.net.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static java.util.function.Predicate.not;

@Configuration
public class ProxyProviderConfig {

    private static final ProxyConfiguration NO_PROXY = new ProxyConfiguration(Proxy.NO_PROXY, null);

    @Bean
    public ProxyProvider proxyProvider(final BelugaScraperProperties properties,
                                       final ProxyConfigurationFactory proxyConfigurationFactory) {
        final ProxyProperties proxyProperties = properties.getHttp().getProxy();

        if (!hasProxyConfiguration(proxyProperties)) {
            return new FixedProxyProvider(NO_PROXY);
        }

        if (proxyProperties.getFixed() != null) {
            return new FixedProxyProvider(proxyConfigurationFactory.create(proxyProperties.getFixed().getValue()));
        }

        final ProxyRotationProperties rotationProperties = proxyProperties.getRotation();
        final List<ProxyConfiguration> proxies = readProxies(Path.of(rotationProperties.getFile())).stream()
                .map(proxyConfigurationFactory::create)
                .toList();

        return switch (rotationProperties.getStrategy()) {
            case ROUND_ROBIN -> new RoundRobinProxyProvider(proxies);
            case RANDOM -> new RandomProxyProvider(proxies);
        };
    }

    private boolean hasProxyConfiguration(final ProxyProperties proxyProperties) {
        return proxyProperties != null &&
                (proxyProperties.getFixed() != null || proxyProperties.getRotation() != null);
    }

    /**
     * Reads the proxies from the file, one per line. Surrounding whitespace is trimmed and blank lines are ignored.
     * The file has already been validated to exist and contain only valid proxies.
     */
    private List<String> readProxies(final Path file) {
        try {
            return Files.readAllLines(file).stream()
                    .map(String::strip)
                    .filter(not(String::isBlank))
                    .toList();
        } catch (final IOException e) {
            throw new IllegalStateException("Failed to read the proxy file " + file + ".", e);
        }
    }
}
