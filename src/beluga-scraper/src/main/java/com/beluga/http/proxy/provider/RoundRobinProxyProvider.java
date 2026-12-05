package com.beluga.http.proxy.provider;

import java.net.Proxy;
import java.util.List;

public class RoundRobinProxyProvider extends ProxyProvider {

    private final List<String> proxies;

    public RoundRobinProxyProvider(final List<String> proxies) {
        this.proxies = proxies;
    }

    @Override
    public Proxy getProxy() {
        return null;
    }
}
