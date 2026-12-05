package com.beluga.http.proxy.provider;

import com.beluga.http.proxy.model.ProxyConfiguration;

import java.util.List;

public class RandomProxyProvider extends ProxyProvider {

    private final List<ProxyConfiguration> proxies;

    public RandomProxyProvider(final List<ProxyConfiguration> proxies) {
        this.proxies = proxies;
    }

    @Override
    public ProxyConfiguration getProxy() {
        return null;
    }
}
