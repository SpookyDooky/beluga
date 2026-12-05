package com.beluga.http.proxy.provider;

import java.net.Proxy;
import java.util.List;

public class RandomProxyProvider extends ProxyProvider {

    private final List<Proxy> proxies;

    public RandomProxyProvider(final List<Proxy> proxies) {
        this.proxies = proxies;
    }

    @Override
    public Proxy getProxy() {
        return null;
    }
}
