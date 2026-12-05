package com.beluga.http.proxy.provider;

import java.net.Proxy;

public class FixedProxyProvider extends ProxyProvider {

    private final Proxy proxy;

    public FixedProxyProvider(final Proxy proxy) {
        this.proxy = proxy;
    }

    @Override
    public Proxy getProxy() {
        return null;
    }
}
