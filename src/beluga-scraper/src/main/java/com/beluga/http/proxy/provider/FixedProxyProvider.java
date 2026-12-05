package com.beluga.http.proxy.provider;

import java.net.Proxy;

public class FixedProxyProvider extends ProxyProvider {

    private final String proxy;

    public FixedProxyProvider(final String proxy) {
        this.proxy = proxy;
    }

    @Override
    public Proxy getProxy() {
        return null;
    }
}
