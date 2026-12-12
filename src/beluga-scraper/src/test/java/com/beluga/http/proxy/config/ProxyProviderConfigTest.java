package com.beluga.http.proxy.config;

import com.beluga.http.proxy.factory.ProxyConfigurationFactory;
import com.beluga.http.proxy.provider.FixedProxyProvider;
import com.beluga.http.proxy.provider.ProxyProvider;
import com.beluga.http.proxy.provider.RandomProxyProvider;
import com.beluga.http.proxy.provider.RoundRobinProxyProvider;
import com.beluga.properties.BelugaScraperProperties;
import com.beluga.properties.http.HttpProperties;
import com.beluga.properties.http.proxy.ProxyProperties;
import com.beluga.properties.http.proxy.ProxyRotationProperties;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.net.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.beluga.properties.http.proxy.ProxyRotationStrategy.RANDOM;
import static com.beluga.properties.http.proxy.ProxyRotationStrategy.ROUND_ROBIN;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProxyProviderConfigTest {

    @TempDir
    private Path directory;

    @Mock
    private BelugaScraperProperties belugaScraperProperties;

    @Mock
    private ProxyConfigurationFactory proxyConfigurationFactory;

    private final ProxyProviderConfig proxyProviderConfig = new ProxyProviderConfig();

    @Test
    void shouldReturnFixedProxyProviderWithoutProxyWhenProxyIsNotConfigured() {
        final HttpProperties httpProperties = Instancio.of(HttpProperties.class)
                .ignore(field(HttpProperties::getProxy))
                .create();
        when(belugaScraperProperties.getHttp()).thenReturn(httpProperties);

        final ProxyProvider proxyProvider = proxyProviderConfig.proxyProvider(belugaScraperProperties, proxyConfigurationFactory);

        assertInstanceOf(FixedProxyProvider.class, proxyProvider);
        assertSame(Proxy.NO_PROXY, proxyProvider.getProxy().getProxy());
        verifyNoInteractions(proxyConfigurationFactory);
    }

    @Test
    void shouldReturnFixedProxyProviderWithoutProxyWhenFixedAndRotationAreNotConfigured() {
        final HttpProperties httpProperties = Instancio.of(HttpProperties.class)
                .ignore(field(ProxyProperties::getFixed))
                .ignore(field(ProxyProperties::getRotation))
                .create();
        when(belugaScraperProperties.getHttp()).thenReturn(httpProperties);

        final ProxyProvider proxyProvider = proxyProviderConfig.proxyProvider(belugaScraperProperties, proxyConfigurationFactory);

        assertInstanceOf(FixedProxyProvider.class, proxyProvider);
        assertSame(Proxy.NO_PROXY, proxyProvider.getProxy().getProxy());
        verifyNoInteractions(proxyConfigurationFactory);
    }

    @Test
    void shouldReturnFixedProxyProviderWhenFixedIsConfigured() {
        final HttpProperties httpProperties = Instancio.of(HttpProperties.class)
                .ignore(field(ProxyProperties::getRotation))
                .create();
        when(belugaScraperProperties.getHttp()).thenReturn(httpProperties);

        final ProxyProvider proxyProvider = proxyProviderConfig.proxyProvider(belugaScraperProperties, proxyConfigurationFactory);

        assertInstanceOf(FixedProxyProvider.class, proxyProvider);
        verify(proxyConfigurationFactory).create(httpProperties.getProxy().getFixed().getValue());
    }

    @Test
    void shouldReturnRoundRobinProxyProviderWhenRoundRobinRotationIsConfigured() throws IOException {
        final Path file = Files.writeString(directory.resolve("proxies.txt"), "http://proxy.example.com:3128\n");
        final HttpProperties httpProperties = Instancio.of(HttpProperties.class)
                .ignore(field(ProxyProperties::getFixed))
                .set(field(ProxyRotationProperties::getFile), file.toString())
                .set(field(ProxyRotationProperties::getStrategy), ROUND_ROBIN)
                .create();
        when(belugaScraperProperties.getHttp()).thenReturn(httpProperties);

        final ProxyProvider proxyProvider = proxyProviderConfig.proxyProvider(belugaScraperProperties, proxyConfigurationFactory);

        assertInstanceOf(RoundRobinProxyProvider.class, proxyProvider);
        verify(proxyConfigurationFactory).create("http://proxy.example.com:3128");
    }

    @Test
    void shouldReturnRandomProxyProviderWhenRandomRotationIsConfigured() throws IOException {
        final Path file = Files.writeString(directory.resolve("proxies.txt"), "http://proxy.example.com:3128\n");
        final HttpProperties httpProperties = Instancio.of(HttpProperties.class)
                .ignore(field(ProxyProperties::getFixed))
                .set(field(ProxyRotationProperties::getFile), file.toString())
                .set(field(ProxyRotationProperties::getStrategy), RANDOM)
                .create();
        when(belugaScraperProperties.getHttp()).thenReturn(httpProperties);

        final ProxyProvider proxyProvider = proxyProviderConfig.proxyProvider(belugaScraperProperties, proxyConfigurationFactory);

        assertInstanceOf(RandomProxyProvider.class, proxyProvider);
        verify(proxyConfigurationFactory).create("http://proxy.example.com:3128");
    }

    @Test
    void shouldCreateEveryProxyFromFileInOrderAndSkipBlankLines() throws IOException {
        final Path file = Files.writeString(
                directory.resolve("proxies.txt"),
                "  http://first.example.com:3128  \n\n   \nsocks5://second.example.com:1080\n"
        );
        final HttpProperties httpProperties = Instancio.of(HttpProperties.class)
                .ignore(field(ProxyProperties::getFixed))
                .set(field(ProxyRotationProperties::getFile), file.toString())
                .create();
        when(belugaScraperProperties.getHttp()).thenReturn(httpProperties);

        proxyProviderConfig.proxyProvider(belugaScraperProperties, proxyConfigurationFactory);

        final InOrder inOrder = inOrder(proxyConfigurationFactory);
        inOrder.verify(proxyConfigurationFactory).create("http://first.example.com:3128");
        inOrder.verify(proxyConfigurationFactory).create("socks5://second.example.com:1080");
        verifyNoMoreInteractions(proxyConfigurationFactory);
    }
}
