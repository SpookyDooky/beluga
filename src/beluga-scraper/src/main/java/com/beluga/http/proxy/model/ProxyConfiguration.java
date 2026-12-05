package com.beluga.http.proxy.model;

import java.net.Proxy;

public class ProxyConfiguration {

    private final Proxy proxy;
    private final
    ProxyCredentials credentials;

    public ProxyConfiguration(final Proxy proxy,
                              final ProxyCredentials credentials) {
        this.proxy = proxy;
        this.credentials = credentials;
    }

    public Proxy getProxy() {
        return proxy;
    }

    public ProxyCredentials getCredentials() {
        return credentials;
    }

    public boolean hasCredentials() {
        return credentials != null;
    }
}
