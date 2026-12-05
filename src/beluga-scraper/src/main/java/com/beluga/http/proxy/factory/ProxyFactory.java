package com.beluga.http.proxy.factory;

import org.springframework.stereotype.Component;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URI;
import java.net.URISyntaxException;

@Component
public class ProxyFactory {

    private Proxy create(final String proxyUri) {
        final URI uri = createUri(proxyUri);

        final Proxy.Type proxyType = getProxyType(uri);
        final InetSocketAddress socketAddress = new InetSocketAddress(uri.getHost(), uri.getPort());

        return null;
    }

    private URI createUri(final String proxyUri) {
        try {
            return new URI(proxyUri);
        } catch (final URISyntaxException e) {
            throw new IllegalArgumentException("Could not create URI for proxy.", e);
        }
    }

    private Proxy.Type getProxyType(final URI uri) {
        final String scheme = uri.getScheme()
                .toLowerCase();

        return switch (scheme) {
            case "http" -> Proxy.Type.HTTP;
            case "socks5" -> Proxy.Type.SOCKS;
            default -> Proxy.Type.DIRECT;
        };
    }
}
