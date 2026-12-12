package com.beluga.http.proxy.factory;

import com.beluga.http.proxy.model.ProxyConfiguration;
import com.beluga.http.proxy.model.ProxyCredentials;
import org.springframework.stereotype.Component;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URI;
import java.net.URISyntaxException;

@Component
public class ProxyConfigurationFactory {

    public ProxyConfiguration create(final String proxyUri) {
        final URI uri = createUri(proxyUri);

        final Proxy proxy = createProxy(uri);
        final ProxyCredentials credentials = createProxyCredentials(uri);

        return new ProxyConfiguration(proxy, credentials);
    }

    private URI createUri(final String proxyUri) {
        try {
            return new URI(proxyUri);
        } catch (final URISyntaxException e) {
            throw new IllegalArgumentException("Could not create URI for proxy.", e);
        }
    }

    private Proxy createProxy(final URI uri) {
        final Proxy.Type proxyType = getProxyType(uri);
        final InetSocketAddress socketAddress = InetSocketAddress.createUnresolved(
                uri.getHost().replace("[", "")
                        .replace("]", ""),
                uri.getPort()
        );

        return new Proxy(proxyType, socketAddress);
    }

    private Proxy.Type getProxyType(final URI uri) {
        final String scheme = uri.getScheme()
                .toLowerCase();

        return switch (scheme) {
            case "http" -> Proxy.Type.HTTP;
            case "socks5" -> Proxy.Type.SOCKS;
            default -> throw new IllegalArgumentException("Unsupported scheme: " + scheme);
        };
    }

    private ProxyCredentials createProxyCredentials(final URI uri) {
        final String rawUserInfo = uri.getUserInfo();

        if (rawUserInfo == null || rawUserInfo.isBlank()) {
            return null;
        }

        final String[] credentials = rawUserInfo.split(":", 2);
        return new ProxyCredentials(credentials[0], credentials[1]);
    }
}
