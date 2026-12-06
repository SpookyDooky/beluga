package com.beluga.http.proxy.provider;

import com.beluga.http.proxy.model.ProxyConfiguration;

/**
 * Provides a fixed proxy.
 */
public class FixedProxyProvider extends ProxyProvider {

    private final ProxyConfiguration proxy;

    public FixedProxyProvider(final ProxyConfiguration proxy) {
        super();
        this.proxy = proxy;
    }

    @Override
    public ProxyConfiguration getProxy() {
        return proxy;
    }
}
