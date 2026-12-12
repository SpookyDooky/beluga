package com.beluga.http.proxy.factory;

import com.beluga.http.proxy.model.ProxyConfiguration;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.net.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProxyConfigurationFactoryTest {

    private final ProxyConfigurationFactory proxyConfigurationFactory = new ProxyConfigurationFactory();

    @Test
    void shouldCreateHttpProxy() {
        final ProxyConfiguration proxyConfiguration = proxyConfigurationFactory.create("http://proxy.example.com:3128");

        final Proxy proxy = proxyConfiguration.getProxy();
        final InetSocketAddress address = (InetSocketAddress) proxy.address();
        assertEquals(Proxy.Type.HTTP, proxy.type());
        assertEquals("proxy.example.com", address.getHostString());
        assertEquals(3128, address.getPort());
    }

    @Test
    void shouldCreateSocksProxy() {
        final ProxyConfiguration proxyConfiguration = proxyConfigurationFactory.create("socks5://proxy.example.com:1080");

        final Proxy proxy = proxyConfiguration.getProxy();
        final InetSocketAddress address = (InetSocketAddress) proxy.address();
        assertEquals(Proxy.Type.SOCKS, proxy.type());
        assertEquals("proxy.example.com", address.getHostString());
        assertEquals(1080, address.getPort());
    }

    @Test
    void shouldCreateProxyForUppercaseScheme() {
        final ProxyConfiguration proxyConfiguration = proxyConfigurationFactory.create("SOCKS5://proxy.example.com:1080");

        assertEquals(Proxy.Type.SOCKS, proxyConfiguration.getProxy().type());
    }

    @Test
    void shouldCreateProxyForIpv4Host() {
        final ProxyConfiguration proxyConfiguration = proxyConfigurationFactory.create("http://10.0.0.5:8080");

        final InetSocketAddress address = (InetSocketAddress) proxyConfiguration.getProxy().address();
        assertEquals("10.0.0.5", address.getHostString());
        assertEquals(8080, address.getPort());
    }

    @Test
    void shouldCreateProxyForIpv6HostWithoutBrackets() {
        final ProxyConfiguration proxyConfiguration = proxyConfigurationFactory.create("socks5://[2001:db8::1]:1080");

        final InetSocketAddress address = (InetSocketAddress) proxyConfiguration.getProxy().address();
        assertEquals("2001:db8::1", address.getHostString());
        assertEquals(1080, address.getPort());
    }

    /**
     * The host has to stay unresolved, so it is looked up on every connection instead of once at startup. localhost is
     * used, because it can always be resolved: a resolved address here means the factory resolved it.
     */
    @Test
    void shouldNotResolveProxyHost() {
        final ProxyConfiguration proxyConfiguration = proxyConfigurationFactory.create("http://localhost:3128");

        final InetSocketAddress address = (InetSocketAddress) proxyConfiguration.getProxy().address();
        assertTrue(address.isUnresolved());
    }

    @Test
    void shouldCreateProxyWithoutCredentials() {
        final ProxyConfiguration proxyConfiguration = proxyConfigurationFactory.create("http://proxy.example.com:3128");

        assertFalse(proxyConfiguration.hasCredentials());
    }

    @Test
    void shouldCreateProxyWithCredentials() {
        final ProxyConfiguration proxyConfiguration = proxyConfigurationFactory.create("http://alice:secret@proxy.example.com:3128");

        assertTrue(proxyConfiguration.hasCredentials());
        assertEquals("alice", proxyConfiguration.getCredentials().getUsername());
        assertEquals("secret", proxyConfiguration.getCredentials().getPassword());
    }

    @Test
    void shouldDecodePercentEncodedCredentials() {
        final ProxyConfiguration proxyConfiguration = proxyConfigurationFactory.create("http://alice%40corp:s3cr%40t%3Ax@proxy.example.com:3128");

        assertEquals("alice@corp", proxyConfiguration.getCredentials().getUsername());
        assertEquals("s3cr@t:x", proxyConfiguration.getCredentials().getPassword());
    }

    @Test
    void shouldKeepPlusSignInPassword() {
        final ProxyConfiguration proxyConfiguration = proxyConfigurationFactory.create("http://alice:a+b@proxy.example.com:3128");

        assertEquals("a+b", proxyConfiguration.getCredentials().getPassword());
    }

    @Test
    void shouldSplitCredentialsOnFirstColon() {
        final ProxyConfiguration proxyConfiguration = proxyConfigurationFactory.create("http://alice:pa:ss@proxy.example.com:3128");

        assertEquals("alice", proxyConfiguration.getCredentials().getUsername());
        assertEquals("pa:ss", proxyConfiguration.getCredentials().getPassword());
    }

    @Test
    void shouldThrowForUnsupportedScheme() {
        assertThrows(IllegalArgumentException.class, () -> proxyConfigurationFactory.create("ftp://proxy.example.com:21"));
    }

    @Test
    void shouldThrowForMalformedUri() {
        assertThrows(IllegalArgumentException.class, () -> proxyConfigurationFactory.create("http://proxy .example.com:3128"));
    }
}
