package com.beluga.http.proxy.provider;

import com.beluga.http.proxy.model.ProxyConfiguration;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RandomProxyProviderTest {

    @Test
    void shouldGetProxyFromProxies() {
        final List<ProxyConfiguration> proxies = Instancio.ofList(ProxyConfiguration.class)
                .size(3)
                .create();
        final RandomProxyProvider proxyProvider = new RandomProxyProvider(proxies);

        for (int i = 0; i < 100; i++) {
            assertTrue(proxies.contains(proxyProvider.getProxy()));
        }
    }

    @Test
    void shouldEventuallyGetEveryProxy() {
        final List<ProxyConfiguration> proxies = Instancio.ofList(ProxyConfiguration.class)
                .size(3)
                .create();
        final RandomProxyProvider proxyProvider = new RandomProxyProvider(proxies);

        final Set<ProxyConfiguration> results = new HashSet<>();
        for (int i = 0; i < 1_000; i++) {
            results.add(proxyProvider.getProxy());
        }

        assertEquals(Set.copyOf(proxies), results);
    }

    @Test
    void shouldGetSameProxyForSingleProxy() {
        final List<ProxyConfiguration> proxies = Instancio.ofList(ProxyConfiguration.class)
                .size(1)
                .create();
        final RandomProxyProvider proxyProvider = new RandomProxyProvider(proxies);

        for (int i = 0; i < 3; i++) {
            assertSame(proxies.getFirst(), proxyProvider.getProxy());
        }
    }
}
