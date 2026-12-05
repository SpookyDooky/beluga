package com.beluga.http.proxy.provider;

import com.beluga.http.proxy.model.ProxyConfiguration;

public class FixedProxyProvider extends ProxyProvider {

    private final ProxyConfiguration proxy;

    public FixedProxyProvider(final ProxyConfiguration proxy) {
        this.proxy = proxy;
    }

    @Override
    public ProxyConfiguration getProxy() {
        return null;
    }
}
