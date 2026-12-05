package com.beluga.http.proxy.provider;

import com.beluga.http.proxy.model.ProxyConfiguration;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;

class FixedProxyProviderTest {

    @Test
    void shouldGetProxy() {
        final ProxyConfiguration proxy = Instancio.create(ProxyConfiguration.class);
        final FixedProxyProvider proxyProvider = new FixedProxyProvider(proxy);

        assertSame(proxy, proxyProvider.getProxy());
    }

    @Test
    void shouldGetSameProxyOnEveryCall() {
        final ProxyConfiguration proxy = Instancio.create(ProxyConfiguration.class);
        final FixedProxyProvider proxyProvider = new FixedProxyProvider(proxy);

        assertSame(proxy, proxyProvider.getProxy());
        assertSame(proxy, proxyProvider.getProxy());
    }
}
